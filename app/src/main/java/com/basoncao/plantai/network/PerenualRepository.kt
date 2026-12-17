package com.basoncao.plantai.network

import com.basoncao.plantai.data.KeyStatusKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Care data from the Perenual API (perenual.com/docs/api), using the
 * user's own API key. The free plan allows 100 requests/day for
 * personal use; commercial use needs a paid Perenual plan.
 *
 * Endpoints (API v2, key as query parameter per Perenual docs):
 *  - GET /api/v2/species-list?key=…&q=<scientific name>
 *  - GET /api/v2/species/details/{id}?key=…
 *  - GET /api/v2/species-care-guide-list?key=…&species_id={id}
 *    (care guides are sample-accessible for species 1–3000 on the
 *    free plan; beyond that they may be premium-gated, in which case
 *    only the structured fields above are shown.)
 *
 * Some records on the free plan return premium-gated placeholder
 * strings instead of real values; those are treated as missing data,
 * never displayed. The key is never logged.
 */
data class PerenualCareInfo(
    val speciesId: Int,
    val scientificName: String,
    val commonName: String?,
    val cycle: String?,
    val watering: String?,
    val wateringBenchmark: String?,
    val sunlight: List<String>,
    val soil: List<String>,
    val hardinessMin: String?,
    val hardinessMax: String?,
    val careLevel: String?,
    val maintenance: String?,
    val growthRate: String?,
    val droughtTolerant: Boolean?,
    val poisonousToHumans: Boolean?,
    val poisonousToPets: Boolean?,
    val indoor: Boolean?
) {
    val hardinessLabel: String?
        get() = when {
            hardinessMin != null && hardinessMax != null &&
                hardinessMin != hardinessMax ->
                "Vùng $hardinessMin–$hardinessMax"
            hardinessMin != null -> "Vùng $hardinessMin"
            hardinessMax != null -> "Vùng $hardinessMax"
            else -> null
        }
}

data class PerenualGuideSection(val type: String, val description: String)

sealed interface PerenualOutcome {
    data class Found(val info: PerenualCareInfo) : PerenualOutcome
    data object NotFound : PerenualOutcome

    /** [kind] is the saved key's health outcome for Settings. */
    data class Failure(
        val message: String,
        val kind: KeyStatusKind = KeyStatusKind.OTHER
    ) : PerenualOutcome
}

sealed interface PerenualGuideOutcome {
    data class Found(val sections: List<PerenualGuideSection>) :
        PerenualGuideOutcome
    /** [kind] is the saved key's health outcome for Settings. */
    data class Failure(
        val message: String,
        val kind: KeyStatusKind = KeyStatusKind.OTHER
    ) : PerenualGuideOutcome
}

/** Pure logic for Perenual care data, unit-tested without network. */
object PerenualCare {
    /** Lowercase, collapse spaces, strip surrounding quotes. */
    fun normalizeName(name: String): String =
        name.trim().trim('\'', '"').lowercase()
            .replace(Regex("\\s+"), " ")

    /**
     * A Perenual record matches only when one of its scientific names
     * equals the candidate exactly (after normalization). Cultivar
     * records ("Genus species 'Cultivar'") never match a plain species
     * name, and near species are rejected.
     */
    fun matchesSpecies(
        candidate: String,
        scientificNames: List<String>
    ): Boolean {
        val target = normalizeName(candidate)
        if (target.isBlank()) return false
        return scientificNames.any { normalizeName(it) == target }
    }

    /**
     * Free-plan premium placeholders ("Upgrade to Premium…") and
     * blanks count as missing data.
     */
    fun cleanValue(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase()
        if ("upgrade" in lower || "premium" in lower ||
            "supreme" in lower
        ) {
            return null
        }
        return trimmed
    }

    fun cleanList(values: List<String>): List<String> =
        values.mapNotNull { cleanValue(it) }.distinct()

    private val sunlightMap = mapOf(
        "full sun" to "Nắng trực tiếp",
        "full sun only if soil kept moist" to
            "Nắng trực tiếp nếu đất luôn ẩm",
        "part sun/part shade" to "Nắng một phần / bóng râm một phần",
        "part shade" to "Bóng râm một phần",
        "filtered shade" to "Bóng râm lọc sáng",
        "deep shade" to "Bóng râm sâu",
        "full shade" to "Bóng râm hoàn toàn"
    )

    private val wateringMap = mapOf(
        "frequent" to "Thường xuyên",
        "average" to "Trung bình",
        "minimum" to "Ít",
        "none" to "Hầu như không tưới"
    )

    private val levelMap = mapOf(
        "low" to "Thấp",
        "medium" to "Trung bình",
        "moderate" to "Trung bình",
        "high" to "Cao"
    )

    private val cycleMap = mapOf(
        "perennial" to "Lâu năm",
        "annual" to "Một năm",
        "biennial" to "Hai năm",
        "herbaceous perennial" to "Thân thảo lâu năm"
    )

    private val soilMap = mapOf(
        "well-drained" to "Thoát nước tốt",
        "sandy" to "Đất cát",
        "loamy" to "Đất thịt",
        "clay" to "Đất sét",
        "rocky" to "Đất đá",
        "dry" to "Khô",
        "moist" to "Ẩm",
        "rich" to "Giàu dinh dưỡng",
        "sphagnum moss" to "Rêu sphagnum",
        "pine bark" to "Vỏ thông",
        "orchid potting mix" to "Giá thể trồng lan"
    )

    private fun translate(value: String?, map: Map<String, String>): String? {
        val cleaned = cleanValue(value) ?: return null
        return map[cleaned.lowercase()] ?: cleaned
    }

    fun sunlightVi(value: String): String? = translate(value, sunlightMap)
    fun wateringVi(value: String?): String? = translate(value, wateringMap)
    fun careLevelVi(value: String?): String? = translate(value, levelMap)
    fun maintenanceVi(value: String?): String? = translate(value, levelMap)
    fun growthRateVi(value: String?): String? = translate(value, levelMap)
    fun cycleVi(value: String?): String? = translate(value, cycleMap)
    fun soilVi(value: String): String? = translate(value, soilMap)

    fun guideSectionVi(type: String): String = when (type.lowercase()) {
        "watering" -> "Tưới nước"
        "sunlight" -> "Ánh sáng"
        "pruning" -> "Cắt tỉa"
        else -> type.replaceFirstChar { it.uppercase() }
    }

    fun errorMessage(httpCode: Int): String = when (httpCode) {
        401, 403 ->
            "API key Perenual không hợp lệ hoặc không có quyền. " +
                "Kiểm tra lại key trong Settings."
        429 ->
            "Đã hết lượt Perenual hôm nay (gói miễn phí 100 lượt/ngày). " +
                "Thử lại vào ngày mai hoặc nâng gói tại perenual.com."
        404 -> "Perenual không có dữ liệu chăm sóc cho loài này."
        in 500..599 ->
            "Máy chủ Perenual đang lỗi (HTTP $httpCode). Thử lại sau."
        else -> "Không tải được dữ liệu chăm sóc Perenual (HTTP $httpCode)."
    }

    /** Key-health kind for an HTTP failure code from Perenual. */
    fun statusKind(httpCode: Int): KeyStatusKind = when (httpCode) {
        429 -> KeyStatusKind.RATE_LIMITED
        401, 403 -> KeyStatusKind.INVALID
        in 500..599 -> KeyStatusKind.SERVER
        else -> KeyStatusKind.OTHER
    }
}

object PerenualRepository {
    private const val BASE = "https://www.perenual.com/api/v2"
    private val json = Json { ignoreUnknownKeys = true }
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val cache = ConcurrentHashMap<String, PerenualOutcome>()
    private val guideCache =
        ConcurrentHashMap<Int, List<PerenualGuideSection>>()

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private class HttpFailure(val code: Int) : Exception("HTTP $code")

    /** GET JSON; throws HttpFailure on non-2xx, IOException on network. */
    private fun getJson(url: String): JsonObject {
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header(
                "User-Agent",
                "PlantAI/1.0 (https://github.com/BasonCao/PlantAI) Android"
            )
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw HttpFailure(response.code)
            val body = response.body?.string()
                ?: throw HttpFailure(response.code)
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun JsonObject.str(key: String): String? =
        PerenualCare.cleanValue(
            runCatching { this[key]?.jsonPrimitive?.contentOrNull }
                .getOrNull()
        )

    private fun JsonObject.strList(key: String): List<String> {
        val array = runCatching { this[key]?.jsonArray }.getOrNull()
            ?: return emptyList()
        return PerenualCare.cleanList(
            array.mapNotNull {
                runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()
            }
        )
    }

    private fun JsonObject.bool(key: String): Boolean? =
        runCatching { this[key]?.jsonPrimitive?.booleanOrNull }
            .getOrNull()

    /**
     * Search by accepted name, then synonyms (capped to save the free
     * daily quota), requiring an exact scientific-name match before
     * spending a second request on the details record.
     */
    suspend fun lookup(
        candidateNames: List<String>,
        apiKey: String
    ): PerenualOutcome {
        val candidates = candidateNames.map { it.trim() }
            .filter { it.isNotBlank() }.distinct().take(3)
        if (candidates.isEmpty() || apiKey.isBlank()) {
            return PerenualOutcome.NotFound
        }
        val cacheKey = candidates.first().lowercase()
        cache[cacheKey]?.let { return it }
        val outcome = withContext(Dispatchers.IO) {
            try {
                var found: PerenualCareInfo? = null
                for (candidate in candidates) {
                    val list = getJson(
                        "$BASE/species-list?key=${encode(apiKey.trim())}" +
                            "&q=${encode(candidate)}"
                    )
                    val data = runCatching { list["data"]?.jsonArray }
                        .getOrNull() ?: JsonArray(emptyList())
                    val match = data.mapNotNull {
                        runCatching { it.jsonObject }.getOrNull()
                    }.firstOrNull { item ->
                        PerenualCare.matchesSpecies(
                            candidate, item.strList("scientific_name")
                        )
                    } ?: continue
                    val id = runCatching {
                        match["id"]?.jsonPrimitive?.intOrNull
                    }.getOrNull() ?: continue
                    val detail = getJson(
                        "$BASE/species/details/$id" +
                            "?key=${encode(apiKey.trim())}"
                    )
                    // Re-verify on the detail record; never show care
                    // data of a different species/cultivar.
                    if (!PerenualCare.matchesSpecies(
                            candidate, detail.strList("scientific_name")
                        )
                    ) {
                        continue
                    }
                    found = parseDetail(id, detail)
                    break
                }
                if (found != null) PerenualOutcome.Found(found)
                else PerenualOutcome.NotFound
            } catch (e: HttpFailure) {
                PerenualOutcome.Failure(
                    PerenualCare.errorMessage(e.code),
                    PerenualCare.statusKind(e.code)
                )
            } catch (e: IOException) {
                PerenualOutcome.Failure(
                    "Không kết nối được tới Perenual (lỗi mạng). " +
                        "Kiểm tra kết nối rồi thử lại.",
                    KeyStatusKind.NETWORK
                )
            } catch (e: Exception) {
                PerenualOutcome.Failure(
                    "Không đọc được dữ liệu chăm sóc Perenual. Thử lại sau."
                )
            }
        }
        // Cache stable results only; errors may succeed on retry.
        if (outcome !is PerenualOutcome.Failure) cache[cacheKey] = outcome
        return outcome
    }

    private fun parseDetail(id: Int, detail: JsonObject): PerenualCareInfo {
        val benchmark = runCatching {
            detail["watering_general_benchmark"]?.jsonObject
        }.getOrNull()
        val benchmarkLabel = benchmark?.let { obj ->
            val value = obj.str("value")
            val unit = obj.str("unit")
            when {
                value == null -> null
                unit?.lowercase() == "days" -> "mỗi $value ngày"
                unit != null -> "mỗi $value $unit"
                else -> "mỗi $value"
            }
        }
        val hardiness = runCatching {
            detail["hardiness"]?.jsonObject
        }.getOrNull()
        return PerenualCareInfo(
            speciesId = id,
            scientificName = detail.strList("scientific_name")
                .firstOrNull() ?: "",
            commonName = detail.str("common_name"),
            cycle = detail.str("cycle"),
            watering = detail.str("watering"),
            wateringBenchmark = benchmarkLabel,
            sunlight = detail.strList("sunlight"),
            soil = detail.strList("soil"),
            hardinessMin = hardiness?.str("min"),
            hardinessMax = hardiness?.str("max"),
            careLevel = detail.str("care_level"),
            maintenance = detail.str("maintenance"),
            growthRate = detail.str("growth_rate"),
            droughtTolerant = detail.bool("drought_tolerant"),
            poisonousToHumans = detail.bool("poisonous_to_humans"),
            poisonousToPets = detail.bool("poisonous_to_pets"),
            indoor = detail.bool("indoor")
        )
    }

    /**
     * Long-form care guide (watering/sunlight/pruning), loaded only on
     * user request to save the free daily quota. On the free plan
     * guides are sample-accessible for species 1–3000; a premium gate
     * or empty guide is reported honestly.
     */
    suspend fun guide(
        speciesId: Int,
        apiKey: String
    ): PerenualGuideOutcome {
        guideCache[speciesId]?.let {
            return PerenualGuideOutcome.Found(it)
        }
        if (apiKey.isBlank()) {
            return PerenualGuideOutcome.Failure(
                "Chưa có API key Perenual. Thêm key trong Settings."
            )
        }
        return withContext(Dispatchers.IO) {
            try {
                val root = getJson(
                    "$BASE/species-care-guide-list" +
                        "?key=${encode(apiKey.trim())}" +
                        "&species_id=$speciesId"
                )
                val data = runCatching { root["data"]?.jsonArray }
                    .getOrNull() ?: JsonArray(emptyList())
                val sections = data.flatMap { entry ->
                    val obj = runCatching { entry.jsonObject }
                        .getOrNull() ?: return@flatMap emptyList()
                    val sectionArray = runCatching {
                        obj["section"]?.jsonArray
                    }.getOrNull() ?: return@flatMap emptyList()
                    sectionArray.mapNotNull { section ->
                        val sectionObj = runCatching {
                            section.jsonObject
                        }.getOrNull() ?: return@mapNotNull null
                        val type = sectionObj.str("type")
                            ?: return@mapNotNull null
                        val description =
                            sectionObj.str("description")
                                ?: return@mapNotNull null
                        PerenualGuideSection(type, description)
                    }
                }
                if (sections.isEmpty()) {
                    PerenualGuideOutcome.Failure(
                        "Perenual chưa mở hướng dẫn chăm sóc chi tiết " +
                            "cho loài này trong gói hiện tại; phần dữ " +
                            "liệu cấu trúc phía trên vẫn dùng được.",
                        // The key itself worked; the guide is gated.
                        KeyStatusKind.OK
                    )
                } else {
                    guideCache[speciesId] = sections
                    PerenualGuideOutcome.Found(sections)
                }
            } catch (e: HttpFailure) {
                PerenualGuideOutcome.Failure(
                    if (e.code == 403 || e.code == 404) {
                        "Hướng dẫn chăm sóc chi tiết của loài này " +
                            "không nằm trong gói Perenual hiện tại " +
                            "(gói miễn phí chỉ mở mẫu một phần loài)."
                    } else {
                        PerenualCare.errorMessage(e.code)
                    },
                    // 403/404 here mean premium-gated guide, not a
                    // bad key; other codes report the key's health.
                    if (e.code == 403 || e.code == 404) {
                        KeyStatusKind.OK
                    } else {
                        PerenualCare.statusKind(e.code)
                    }
                )
            } catch (e: IOException) {
                PerenualGuideOutcome.Failure(
                    "Không kết nối được tới Perenual (lỗi mạng). " +
                        "Kiểm tra kết nối rồi thử lại.",
                    KeyStatusKind.NETWORK
                )
            } catch (e: Exception) {
                PerenualGuideOutcome.Failure(
                    "Không đọc được hướng dẫn chăm sóc Perenual. " +
                        "Thử lại sau."
                )
            }
        }
    }
}
