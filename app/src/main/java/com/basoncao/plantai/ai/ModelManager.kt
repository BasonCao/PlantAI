package com.basoncao.plantai.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Pure SHA-256 helper, unit-tested without Android. */
object Sha256 {
    fun hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun matches(file: File, expectedHex: String): Boolean =
        expectedHex.isNotBlank() && hex(file).equals(expectedHex.trim(), ignoreCase = true)
}

@Serializable
data class ModelManifestEntry(
    val id: String,
    val name: String = "",
    val version: String = "",
    /** e.g. "disease-triage" or "identification". */
    val task: String = "",
    val url: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0,
    val license: String = "",
    val licenseUrl: String = "",
    val minAppVersion: String = "",
    val labels: List<String> = emptyList()
)

@Serializable
data class ModelManifest(val models: List<ModelManifestEntry> = emptyList())

data class InstalledModel(
    val entry: ModelManifestEntry,
    val file: File,
    val sizeBytes: Long
)

sealed interface ModelOutcome<out T> {
    data class Success<T>(val value: T) : ModelOutcome<T>
    data class Failure(val message: String) : ModelOutcome<Nothing>
}

/**
 * Downloads optional LiteRT models on demand from a user-configured
 * manifest. No model weights are bundled in the APK, and a download is
 * only kept after its SHA-256 matches the manifest.
 */
class ModelManager(context: Context) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val modelsDir: File
        get() = File(appContext.filesDir, "models").apply { mkdirs() }

    fun installedModels(): List<InstalledModel> =
        modelsDir.listFiles { file -> file.name.endsWith(".json") }
            .orEmpty()
            .mapNotNull { sidecar ->
                runCatching {
                    val entry = json.decodeFromString<ModelManifestEntry>(sidecar.readText())
                    val modelFile = File(modelsDir, modelFileName(entry))
                    if (modelFile.exists()) {
                        InstalledModel(entry, modelFile, modelFile.length())
                    } else null
                }.getOrNull()
            }
            .sortedBy { it.entry.id }

    fun installedForTask(task: String): InstalledModel? =
        installedModels().firstOrNull { it.entry.task == task }

    fun totalSizeBytes(): Long = installedModels().sumOf { it.sizeBytes }

    suspend fun fetchManifest(url: String): ModelOutcome<List<ModelManifestEntry>> =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) {
                return@withContext ModelOutcome.Failure(
                    "Chưa cấu hình URL manifest model. Hãy nhập URL trong Settings."
                )
            }
            runCatching {
                val request = Request.Builder().url(url.trim()).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ModelOutcome.Failure(
                            "Tải manifest thất bại: HTTP ${response.code}."
                        )
                    }
                    val body = response.body?.string()
                        ?: return@withContext ModelOutcome.Failure("Manifest rỗng.")
                    val manifest = json.decodeFromString<ModelManifest>(body)
                    ModelOutcome.Success(manifest.models)
                }
            }.getOrElse { error ->
                ModelOutcome.Failure(
                    "Không tải được manifest: ${error.message ?: error.javaClass.simpleName}"
                )
            }
        }

    suspend fun download(
        entry: ModelManifestEntry,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): ModelOutcome<InstalledModel> = withContext(Dispatchers.IO) {
        if (entry.url.isBlank() || entry.sha256.isBlank()) {
            return@withContext ModelOutcome.Failure(
                "Manifest thiếu URL hoặc SHA-256 cho model ${entry.id}; không tải model không kiểm chứng được."
            )
        }
        runCatching {
            val request = Request.Builder().url(entry.url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ModelOutcome.Failure(
                        "Tải model thất bại: HTTP ${response.code}."
                    )
                }
                val body = response.body
                    ?: return@withContext ModelOutcome.Failure("Máy chủ không trả dữ liệu model.")
                val total = body.contentLength().takeIf { it > 0 } ?: entry.sizeBytes
                val temp = File(modelsDir, modelFileName(entry) + ".part")
                var downloaded = 0L
                body.byteStream().use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
                if (!Sha256.matches(temp, entry.sha256)) {
                    temp.delete()
                    return@withContext ModelOutcome.Failure(
                        "SHA-256 của model tải về không khớp manifest. Đã xóa file và không cài model."
                    )
                }
                val dest = File(modelsDir, modelFileName(entry))
                if (dest.exists()) dest.delete()
                if (!temp.renameTo(dest)) {
                    temp.copyTo(dest, overwrite = true)
                    temp.delete()
                }
                File(modelsDir, sidecarName(entry))
                    .writeText(json.encodeToString(entry))
                ModelOutcome.Success(InstalledModel(entry, dest, dest.length()))
            }
        }.getOrElse { error ->
            ModelOutcome.Failure(
                "Không tải được model: ${error.message ?: error.javaClass.simpleName}"
            )
        }
    }

    fun delete(model: InstalledModel) {
        model.file.delete()
        File(modelsDir, sidecarName(model.entry)).delete()
    }

    private fun modelFileName(entry: ModelManifestEntry): String =
        "${entry.id}-${entry.version}.tflite".replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun sidecarName(entry: ModelManifestEntry): String =
        "${entry.id}-${entry.version}.json".replace(Regex("[^A-Za-z0-9._-]"), "_")
}
