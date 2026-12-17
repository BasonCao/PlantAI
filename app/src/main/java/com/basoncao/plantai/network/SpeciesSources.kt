package com.basoncao.plantai.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val SPECIES_SOURCES_USER_AGENT =
    "PlantAI/1.0 (https://github.com/BasonCao/PlantAI) Android"

private val speciesSourcesClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", SPECIES_SOURCES_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
            )
        }
        .build()
}

private val speciesSourcesJson = Json { ignoreUnknownKeys = true }

private fun encodeQuery(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

/** GET JSON body, null on 404, throws on other HTTP/network errors. */
private fun getJson(url: String): JsonObject? {
    val request = Request.Builder().url(url).build()
    speciesSourcesClient.newCall(request).execute().use { response ->
        if (response.code == 404) return null
        if (!response.isSuccessful) {
            throw IllegalStateException("HTTP ${response.code}")
        }
        val body = response.body?.string() ?: return null
        // POWO sometimes sits behind a bot check returning HTML.
        if (!body.trimStart().startsWith("{")) {
            throw IllegalStateException("HTTP ${response.code} (non-JSON)")
        }
        return speciesSourcesJson.parseToJsonElement(body).jsonObject
    }
}

private fun JsonObject?.str(key: String): String? =
    this?.get(key)?.let {
        runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()
    }?.takeIf { it.isNotBlank() }

// ---------------------------------------------------------------- POWO

data class PowoInfo(
    val name: String,
    val authors: String?,
    val status: String?,
    val acceptedName: String?,
    val nativeRegions: List<String>,
    val introducedRegions: List<String>,
    val traits: List<String>,
    val taxonUrl: String
)

sealed interface PowoOutcome {
    data class Found(val info: PowoInfo) : PowoOutcome
    data object NotFound : PowoOutcome
    data class Failure(val message: String) : PowoOutcome
}

/**
 * Kew Plants of the World Online public API (no key):
 *   GET https://powo.science.kew.org/api/2/search?q={name}
 *   GET https://powo.science.kew.org/api/2/taxon/{fqId}?fields=distribution
 * Endpoint shape follows Kew's own pykew client. POWO is occasionally
 * behind a bot check, so failures are reported honestly and the UI
 * always offers the POWO lookup link as a fallback.
 */
object PowoRepository {
    private val cache = ConcurrentHashMap<String, PowoOutcome>()

    fun searchUrl(name: String): String =
        "https://powo.science.kew.org/results?q=" + encodeQuery(name)

    suspend fun lookup(names: List<String>): PowoOutcome {
        val candidates = names.map { it.trim() }
            .filter { it.isNotBlank() }.distinct().take(4)
        if (candidates.isEmpty()) return PowoOutcome.NotFound
        val cacheKey = candidates.first().lowercase()
        cache[cacheKey]?.let { return it }
        val outcome = withContext(Dispatchers.IO) { lookupNetwork(candidates) }
        if (outcome !is PowoOutcome.Failure) cache[cacheKey] = outcome
        return outcome
    }

    private fun lookupNetwork(candidates: List<String>): PowoOutcome {
        var sawError = false
        for (name in candidates) {
            try {
                val search = getJson(
                    "https://powo.science.kew.org/api/2/search?q=" +
                        encodeQuery(name)
                ) ?: continue
                val results = search["results"]?.jsonArray
                    ?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                    .orEmpty()
                val match = results.firstOrNull {
                    it.str("name")?.equals(name, ignoreCase = true) == true &&
                        it["accepted"]?.jsonPrimitive?.booleanOrNull == true
                } ?: results.firstOrNull {
                    it.str("name")?.equals(name, ignoreCase = true) == true
                } ?: continue
                val fqId = match.str("fqId") ?: match.str("id") ?: continue
                val taxon = getJson(
                    "https://powo.science.kew.org/api/2/taxon/" +
                        encodeQuery(fqId) + "?fields=distribution"
                ) ?: continue
                return PowoOutcome.Found(parseTaxon(taxon, match, fqId))
            } catch (e: Exception) {
                sawError = true
            }
        }
        return if (sawError) {
            PowoOutcome.Failure(
                "Không tải được dữ liệu POWO lúc này (máy chủ Kew có thể " +
                    "đang chặn truy cập tự động). Bạn có thể mở link tra " +
                    "cứu POWO bên dưới."
            )
        } else {
            PowoOutcome.NotFound
        }
    }

    private fun parseTaxon(
        taxon: JsonObject,
        searchHit: JsonObject,
        fqId: String
    ): PowoInfo {
        val distribution = taxon["distribution"]?.jsonObject
        fun regions(key: String): List<String> =
            distribution?.get(key)?.jsonArray
                ?.mapNotNull {
                    runCatching { it.jsonObject.str("name") }.getOrNull()
                }
                ?.distinct().orEmpty()
        val synonymOf = taxon["synonymOf"]?.jsonObject
        return PowoInfo(
            name = taxon.str("name") ?: searchHit.str("name") ?: "",
            authors = taxon.str("authors") ?: taxon.str("author")
                ?: searchHit.str("authors"),
            status = taxon.str("taxonomicStatus") ?: taxon.str("status")
                ?: if (searchHit["accepted"]?.jsonPrimitive?.booleanOrNull == true) {
                    "Accepted"
                } else {
                    null
                },
            acceptedName = synonymOf?.str("name"),
            nativeRegions = regions("natives"),
            introducedRegions = regions("introduced"),
            traits = collectTraits(taxon),
            taxonUrl = "https://powo.science.kew.org/taxon/$fqId"
        )
    }

    /** Lifeform/climate/habit fields, wherever the API nests them. */
    private fun collectTraits(root: JsonObject): List<String> {
        val wanted = listOf("lifeform", "lifeForm", "climate", "habit")
        val found = mutableListOf<String>()
        fun walk(element: JsonElement, depth: Int) {
            if (depth > 4 || found.size >= 6) return
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return
            for ((key, value) in obj) {
                if (key in wanted) {
                    val text = runCatching {
                        value.jsonPrimitive.contentOrNull
                    }.getOrNull()
                    if (!text.isNullOrBlank()) found.add("$key: $text")
                }
                walk(value, depth + 1)
            }
        }
        walk(root, 0)
        return found.distinct()
    }
}

// ---------------------------------------------------------- iNaturalist

data class InatPhoto(
    val imageUrl: String,
    val attribution: String,
    val license: String,
    val observationUrl: String
)

sealed interface InatOutcome {
    data class Found(val photos: List<InatPhoto>) : InatOutcome
    data object NotFound : InatOutcome
    data class Failure(val message: String) : InatOutcome
}

/** Pure licence filter, unit-tested: open licences only, no NC/ND. */
object InatLicenses {
    val allowed: Set<String> = setOf("cc0", "cc-by", "cc-by-sa")

    fun isAllowed(licenseCode: String?): Boolean =
        licenseCode?.lowercase() in allowed

    fun label(licenseCode: String): String = when (licenseCode.lowercase()) {
        "cc0" -> "CC0"
        "cc-by" -> "CC BY"
        "cc-by-sa" -> "CC BY-SA"
        else -> licenseCode.uppercase()
    }
}

/**
 * iNaturalist API v1 (public read, no auth): resolve the taxon by
 * scientific name (matched_term must equal the queried name, so synonym
 * matches like Dracaena -> Sansevieria are accepted but wrong species
 * are not), then research-grade observations with open-licence photos.
 */
object InatRepository {
    private val cache = ConcurrentHashMap<String, InatOutcome>()

    suspend fun lookup(names: List<String>): InatOutcome {
        val candidates = names.map { it.trim() }
            .filter { it.isNotBlank() }.distinct().take(4)
        if (candidates.isEmpty()) return InatOutcome.NotFound
        val cacheKey = candidates.first().lowercase()
        cache[cacheKey]?.let { return it }
        val outcome = withContext(Dispatchers.IO) { lookupNetwork(candidates) }
        if (outcome !is InatOutcome.Failure) cache[cacheKey] = outcome
        return outcome
    }

    private fun lookupNetwork(candidates: List<String>): InatOutcome {
        var sawError = false
        for (name in candidates) {
            try {
                val taxonId = resolveTaxonId(name) ?: continue
                val photos = fetchPhotos(taxonId)
                if (photos.isNotEmpty()) return InatOutcome.Found(photos)
                return InatOutcome.NotFound
            } catch (e: Exception) {
                sawError = true
            }
        }
        return if (sawError) {
            InatOutcome.Failure(
                "Không tải được ảnh iNaturalist lúc này (lỗi mạng)."
            )
        } else {
            InatOutcome.NotFound
        }
    }

    private fun resolveTaxonId(name: String): Long? {
        val root = getJson(
            "https://api.inaturalist.org/v1/taxa?q=" + encodeQuery(name) +
                "&rank=species&per_page=5"
        ) ?: return null
        val results = root["results"]?.jsonArray
            ?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            .orEmpty()
        val match = results.firstOrNull { taxon ->
            taxon.str("name")?.equals(name, ignoreCase = true) == true ||
                taxon.str("matched_term")
                    ?.equals(name, ignoreCase = true) == true
        } ?: return null
        return match["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
    }

    private fun fetchPhotos(taxonId: Long): List<InatPhoto> {
        val root = getJson(
            "https://api.inaturalist.org/v1/observations?taxon_id=$taxonId" +
                "&quality_grade=research" +
                "&photo_license=cc0,cc-by,cc-by-sa" +
                "&photos=true&per_page=30&order_by=votes"
        ) ?: return emptyList()
        val photos = mutableListOf<InatPhoto>()
        val seen = mutableSetOf<String>()
        val observations = root["results"]?.jsonArray
            ?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            .orEmpty()
        for (observation in observations) {
            if (photos.size >= 6) break
            // Belt and braces: research grade only, exact taxon only.
            if (observation.str("quality_grade") != "research") continue
            val obsTaxonId = observation["taxon"]?.jsonObject
                ?.get("id")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            if (obsTaxonId != taxonId) continue
            val observationId = observation["id"]?.jsonPrimitive
                ?.contentOrNull ?: continue
            val obsPhotos = observation["photos"]?.jsonArray
                ?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                .orEmpty()
            for (photo in obsPhotos) {
                if (photos.size >= 6) break
                val license = photo.str("license_code") ?: continue
                if (!InatLicenses.isAllowed(license)) continue
                val photoId = photo["id"]?.jsonPrimitive?.contentOrNull
                    ?: continue
                if (!seen.add(photoId)) continue
                val squareUrl = photo.str("url") ?: continue
                photos.add(
                    InatPhoto(
                        imageUrl = squareUrl
                            .replace("/square.", "/medium."),
                        attribution = WikipediaText.stripHtml(
                            photo.str("attribution")
                        ).ifBlank { "iNaturalist" },
                        license = InatLicenses.label(license),
                        observationUrl =
                            "https://www.inaturalist.org/observations/" +
                            observationId
                    )
                )
            }
        }
        return photos
    }
}
