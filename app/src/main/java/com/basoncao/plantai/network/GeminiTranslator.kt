package com.basoncao.plantai.network

import com.basoncao.plantai.data.KeyStatusKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Pure logic for Gemini translation, unit-tested without network. */
object GeminiTranslation {
    /**
     * Stable Flash-Lite model ids per Google's Gemini API model docs
     * (ai.google.dev/gemini-api/docs/models): gemini-3.5-flash-lite is
     * listed Stable; gemini-3.1-flash-lite is the fallback if a project
     * cannot access the primary model (HTTP 404).
     */
    val models: List<String> = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite"
    )

    /** Offer translation only for non-Vietnamese source text. */
    fun shouldOffer(language: String?): Boolean =
        !language.isNullOrBlank() && language.lowercase() != "vi"

    /** Cache key: species + SHA-256 of the source text. */
    fun cacheKey(speciesName: String, sourceText: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sourceText.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return speciesName.trim().lowercase() + "|" + digest
    }

    /** Masked key label for Settings, e.g. "••••a1b2". Never the key. */
    fun maskKey(key: String): String {
        val trimmed = key.trim()
        return if (trimmed.length <= 4) "••••"
        else "••••" + trimmed.takeLast(4)
    }

    /** Key-health kind for an HTTP failure code from Gemini. */
    fun statusKind(httpCode: Int): KeyStatusKind = when (httpCode) {
        429 -> KeyStatusKind.RATE_LIMITED
        400, 401, 403 -> KeyStatusKind.INVALID
        in 500..599 -> KeyStatusKind.SERVER
        else -> KeyStatusKind.OTHER
    }

    /**
     * Key trial order: start from the last key that worked, then wrap
     * around through the remaining keys exactly once.
     */
    fun keyOrder(startIndex: Int, keyCount: Int): List<Int> {
        if (keyCount <= 0) return emptyList()
        val start = ((startIndex % keyCount) + keyCount) % keyCount
        return (0 until keyCount).map { (start + it) % keyCount }
    }

    /**
     * Rotate to the next key only when this key cannot succeed:
     * quota exhausted (429) or key invalid/forbidden (400/403).
     * Network errors are handled separately and must not burn the list.
     */
    fun shouldRotateKey(httpCode: Int): Boolean =
        httpCode == 429 || httpCode == 400 || httpCode == 403

    fun errorMessage(httpCode: Int): String = when (httpCode) {
        400, 403 ->
            "API key Gemini không hợp lệ hoặc không có quyền dùng mô hình này. " +
                "Kiểm tra lại key trong Cài đặt."
        429 ->
            "Đã hết lượt miễn phí Gemini (giới hạn theo phút/ngày của dự án). " +
                "Thử lại sau hoặc thêm key từ dự án khác trong Cài đặt."
        404 ->
            "Mô hình dịch Gemini không khả dụng cho dự án của key này."
        in 500..599 ->
            "Máy chủ Gemini đang lỗi (HTTP $httpCode). Thử lại sau."
        else -> "Dịch thất bại (HTTP $httpCode)."
    }

    fun prompt(sourceText: String): String =
        "Bạn là dịch giả chuyên ngành thực vật. Hãy dịch đoạn văn tiếng Anh " +
            "sau sang tiếng Việt tự nhiên, chính xác.\n" +
            "Yêu cầu bắt buộc:\n" +
            "- Chỉ trả về bản dịch, không giải thích, không thêm tiêu đề.\n" +
            "- Giữ nguyên tên khoa học Latin, tên riêng, số liệu và đơn vị đo.\n" +
            "- Không thêm, không bớt thông tin so với bản gốc.\n\n" +
            "Đoạn văn cần dịch:\n" + sourceText
}

sealed interface GeminiOutcome {
    data class Success(val text: String, val usedKeyIndex: Int) : GeminiOutcome
    data class Failure(val message: String) : GeminiOutcome
}

/**
 * Translates English species descriptions to Vietnamese with the user's
 * own Gemini API keys (Flash-Lite). Keys are tried in rotation order;
 * quota/invalid-key failures move to the next key, network failures
 * retry once on the same key and then stop instead of burning the list.
 * Successful translations are cached in memory per species + text hash
 * so fold/unfold and revisiting a species do not spend quota again.
 * Keys are sent only in the x-goog-api-key header, never logged.
 */
object GeminiTranslator {
    private val json = Json { ignoreUnknownKeys = true }
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
    private val cache = ConcurrentHashMap<String, String>()

    fun cached(speciesName: String, sourceText: String): String? =
        cache[GeminiTranslation.cacheKey(speciesName, sourceText)]

    /**
     * @param onProgress called with (attempt number starting at 1, total
     * keys) whenever a new key is about to be tried, for UI status.
     * @param onKeyResult called after every real API attempt with the
     * key index and its health outcome, so Settings can show which
     * saved keys work and which are failing. Not called for cache hits.
     */
    suspend fun translate(
        apiKeys: List<String>,
        startKeyIndex: Int,
        speciesName: String,
        sourceText: String,
        onProgress: (attempt: Int, total: Int) -> Unit = { _, _ -> },
        onKeyResult: (keyIndex: Int, kind: KeyStatusKind) -> Unit =
            { _, _ -> }
    ): GeminiOutcome {
        val keys = apiKeys.map { it.trim() }.filter { it.isNotBlank() }
        if (keys.isEmpty()) {
            return GeminiOutcome.Failure(
                "Chưa có API key Gemini. Thêm key trong Cài đặt để dịch."
            )
        }
        val cacheKey = GeminiTranslation.cacheKey(speciesName, sourceText)
        cache[cacheKey]?.let {
            return GeminiOutcome.Success(it, startKeyIndex.coerceIn(0, keys.lastIndex))
        }
        return withContext(Dispatchers.IO) {
            var lastFailure: String? = null
            val order = GeminiTranslation.keyOrder(startKeyIndex, keys.size)
            for ((attempt, keyIndex) in order.withIndex()) {
                onProgress(attempt + 1, keys.size)
                when (val result = translateWithKey(keys[keyIndex], sourceText)) {
                    is KeyResult.Success -> {
                        onKeyResult(keyIndex, KeyStatusKind.OK)
                        cache[cacheKey] = result.text
                        return@withContext GeminiOutcome.Success(result.text, keyIndex)
                    }
                    is KeyResult.Rotate -> {
                        onKeyResult(keyIndex, result.kind)
                        lastFailure = result.message
                    }
                    is KeyResult.Fatal -> {
                        onKeyResult(keyIndex, result.kind)
                        return@withContext GeminiOutcome.Failure(
                            result.message
                        )
                    }
                }
            }
            GeminiOutcome.Failure(
                "Đã thử hết ${keys.size} key Gemini nhưng chưa dịch được. " +
                    (lastFailure ?: "")
            )
        }
    }

    private sealed interface KeyResult {
        data class Success(val text: String) : KeyResult
        /** This key cannot succeed; try the next one. */
        data class Rotate(
            val message: String,
            val kind: KeyStatusKind
        ) : KeyResult
        /** Stop entirely (network/server), do not burn remaining keys. */
        data class Fatal(
            val message: String,
            val kind: KeyStatusKind
        ) : KeyResult
    }

    private fun translateWithKey(apiKey: String, sourceText: String): KeyResult {
        var networkRetries = 0
        while (true) {
            try {
                return callModels(apiKey, sourceText)
            } catch (e: IOException) {
                // One retry on the same key, then report the network
                // error instead of rotating through every key.
                if (networkRetries >= 1) {
                    return KeyResult.Fatal(
                        "Không kết nối được tới Gemini (lỗi mạng). " +
                            "Kiểm tra kết nối rồi thử lại.",
                        KeyStatusKind.NETWORK
                    )
                }
                networkRetries++
            }
        }
    }

    private fun callModels(apiKey: String, sourceText: String): KeyResult {
        var lastCode = 0
        for (model in GeminiTranslation.models) {
            val (code, body) = postGenerateContent(apiKey, model, sourceText)
            when {
                code == 200 -> {
                    val text = extractText(body)
                    return if (text.isNullOrBlank()) {
                        KeyResult.Fatal(
                            "Gemini không trả về bản dịch. Thử lại sau.",
                            KeyStatusKind.SERVER
                        )
                    } else {
                        KeyResult.Success(text.trim())
                    }
                }
                // Model not available to this project: try the fallback
                // model with the same key before rotating keys.
                code == 404 -> lastCode = code
                GeminiTranslation.shouldRotateKey(code) ->
                    return KeyResult.Rotate(
                        GeminiTranslation.errorMessage(code),
                        GeminiTranslation.statusKind(code)
                    )
                else -> return KeyResult.Fatal(
                    GeminiTranslation.errorMessage(code),
                    GeminiTranslation.statusKind(code)
                )
            }
        }
        return KeyResult.Rotate(
            GeminiTranslation.errorMessage(lastCode),
            GeminiTranslation.statusKind(lastCode)
        )
    }

    private fun postGenerateContent(
        apiKey: String,
        model: String,
        sourceText: String
    ): Pair<Int, String?> {
        val payload = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    putJsonArray("parts") {
                        addJsonObject {
                            put("text", GeminiTranslation.prompt(sourceText))
                        }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.2)
                put("maxOutputTokens", 4096)
            }
        }
        val request = Request.Builder()
            .url(
                "https://generativelanguage.googleapis.com/v1beta/models/" +
                    "$model:generateContent"
            )
            .header("x-goog-api-key", apiKey)
            .post(
                payload.toString()
                    .toRequestBody("application/json".toMediaType())
            )
            .build()
        client.newCall(request).execute().use { response ->
            return response.code to response.body?.string()
        }
    }

    private fun extractText(body: String?): String? {
        if (body.isNullOrBlank()) return null
        val root: JsonObject = runCatching {
            json.parseToJsonElement(body).jsonObject
        }.getOrNull() ?: return null
        val parts = root["candidates"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray ?: return null
        return parts.mapNotNull {
            it.jsonObject["text"]?.jsonPrimitive?.contentOrNull
        }.joinToString("").takeIf { it.isNotBlank() }
    }
}
