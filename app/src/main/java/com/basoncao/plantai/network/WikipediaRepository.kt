package com.basoncao.plantai.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** A real species photo whose Commons licence metadata was verified. */
data class LicensedPhoto(
    val imageUrl: String,
    val filePageUrl: String,
    val author: String,
    val license: String
) {
    /** Attribution line shown under the photo, e.g. "Ảnh: KENPEI · CC BY-SA 3.0 · Wikimedia Commons". */
    val attribution: String
        get() = WikipediaText.attribution(author, license)
}

data class WikipediaInfo(
    val language: String,
    val title: String,
    val extract: String,
    val articleUrl: String,
    val photo: LicensedPhoto?
)

sealed interface WikipediaOutcome {
    data class Found(val info: WikipediaInfo) : WikipediaOutcome
    data object NotFound : WikipediaOutcome
    data class Failure(val message: String) : WikipediaOutcome
}

/** Pure text/URL helpers, unit-tested without network or Android. */
object WikipediaText {
    /** Vietnamese Wikipedia first, English as fallback. */
    val languageOrder: List<String> = listOf("vi", "en")

    /** Strip HTML tags/entities from Commons Artist/Credit metadata. */
    fun stripHtml(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw
            .replace(Regex("(?is)<br\\s*/?>"), " ")
            .replace(Regex("(?s)<[^>]+>"), " ")
        text = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
        text = Regex("&#(\\d+);").replace(text) { match ->
            match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
        }
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun attribution(author: String, license: String): String {
        val parts = mutableListOf<String>()
        if (author.isNotBlank()) parts.add("Ảnh: $author")
        if (license.isNotBlank()) parts.add(license)
        parts.add("Wikimedia Commons")
        return parts.joinToString(" · ")
    }

    /**
     * Commons file name from an upload.wikimedia.org URL, or null when the
     * image is not hosted on Commons (e.g. a local non-free upload on a
     * language Wikipedia), in which case we do not display it.
     * Handles both original and /thumb/ URLs.
     */
    fun commonsFileName(imageUrl: String?): String? {
        if (imageUrl.isNullOrBlank()) return null
        val path = imageUrl.substringBefore('?')
        val marker = "/wikipedia/commons/"
        val index = path.indexOf(marker)
        if (index < 0) return null
        val rest = path.substring(index + marker.length)
        val segments = rest.split('/').filter { it.isNotBlank() }
        // thumb/a/ab/File.jpg/330px-File.jpg  or  a/ab/File.jpg
        val fileSegment = when {
            segments.firstOrNull() == "thumb" && segments.size >= 4 -> segments[3]
            segments.size >= 3 -> segments[2]
            else -> return null
        }
        val decoded = runCatching {
            URLDecoder.decode(fileSegment, "UTF-8")
        }.getOrDefault(fileSegment)
        return decoded.replace('_', ' ').takeIf { it.isNotBlank() }
    }
}

/**
 * Wikipedia/Wikidata/Commons enrichment for the species detail screen.
 * No API key; descriptive User-Agent per Wikimedia policy. Results are
 * cached in memory per scientific name so fold/unfold and returning to
 * the detail do not refetch. Photos are only returned when Commons
 * licence metadata (LicenseShortName) could be read.
 */
object WikipediaRepository {
    private const val USER_AGENT =
        "PlantAI/1.0 (https://github.com/BasonCao/PlantAI) Android"

    private val json = Json { ignoreUnknownKeys = true }
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json")
                        .build()
                )
            }
            .build()
    }

    private val cache = ConcurrentHashMap<String, WikipediaOutcome>()

    /**
     * Look up [names] (accepted scientific name first, then synonyms) on
     * Vietnamese Wikipedia, falling back to English.
     */
    suspend fun lookup(names: List<String>): WikipediaOutcome {
        val candidates = names.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(4)
        if (candidates.isEmpty()) return WikipediaOutcome.NotFound
        val cacheKey = candidates.first().lowercase()
        cache[cacheKey]?.let { return it }
        val outcome = withContext(Dispatchers.IO) { lookupNetwork(candidates) }
        // Cache stable answers only; network failures may succeed later.
        if (outcome !is WikipediaOutcome.Failure) cache[cacheKey] = outcome
        return outcome
    }

    private fun lookupNetwork(candidates: List<String>): WikipediaOutcome {
        var sawNetworkError = false
        for (language in WikipediaText.languageOrder) {
            for (name in candidates) {
                val summary = try {
                    fetchSummary(language, name)
                } catch (e: Exception) {
                    sawNetworkError = true
                    null
                } ?: continue
                val photo = resolvePhoto(summary)
                return WikipediaOutcome.Found(
                    WikipediaInfo(
                        language = language,
                        title = summary.title,
                        extract = summary.extract,
                        articleUrl = summary.articleUrl,
                        photo = photo
                    )
                )
            }
        }
        return if (sawNetworkError) {
            WikipediaOutcome.Failure(
                "Không tải được thông tin Wikipedia (lỗi mạng). " +
                    "Phần phân loại GBIF vẫn hiển thị bình thường."
            )
        } else {
            WikipediaOutcome.NotFound
        }
    }

    private data class Summary(
        val title: String,
        val extract: String,
        val articleUrl: String,
        val imageUrl: String?,
        val wikibaseItem: String?
    )

    private fun fetchSummary(language: String, name: String): Summary? {
        val title = URLEncoder.encode(name.replace(' ', '_'), "UTF-8")
            .replace("+", "%20")
        val body = get("https://$language.wikipedia.org/api/rest_v1/page/summary/$title")
            ?: return null
        val root = json.parseToJsonElement(body).jsonObject
        if (root["type"]?.jsonPrimitive?.contentOrNull == "disambiguation") {
            return null
        }
        val extract = root["extract"]?.jsonPrimitive?.contentOrNull
            ?.trim().orEmpty()
        if (extract.isBlank()) return null
        val pageTitle = root["title"]?.jsonPrimitive?.contentOrNull ?: name
        val articleUrl = root["content_urls"]?.jsonObject
            ?.get("desktop")?.jsonObject
            ?.get("page")?.jsonPrimitive?.contentOrNull
            ?: "https://$language.wikipedia.org/wiki/" +
            pageTitle.replace(' ', '_')
        val imageUrl = root["originalimage"]?.jsonObject
            ?.get("source")?.jsonPrimitive?.contentOrNull
            ?: root["thumbnail"]?.jsonObject
                ?.get("source")?.jsonPrimitive?.contentOrNull
        return Summary(
            title = pageTitle,
            extract = extract,
            articleUrl = articleUrl,
            imageUrl = imageUrl,
            wikibaseItem = root["wikibase_item"]
                ?.jsonPrimitive?.contentOrNull
        )
    }

    /**
     * Licensed photo for the article: the summary image when it lives on
     * Commons with readable licence metadata, otherwise Wikidata P18.
     * Returns null (vector placeholder stays) when licence is unknown.
     */
    private fun resolvePhoto(summary: Summary): LicensedPhoto? {
        WikipediaText.commonsFileName(summary.imageUrl)?.let { fileName ->
            commonsPhoto(fileName)?.let { return it }
        }
        val item = summary.wikibaseItem ?: return null
        val fileName = try {
            wikidataImageFileName(item)
        } catch (e: Exception) {
            null
        } ?: return null
        return commonsPhoto(fileName)
    }

    private fun wikidataImageFileName(item: String): String? {
        val url = "https://www.wikidata.org/w/api.php?action=wbgetclaims" +
            "&entity=${encode(item)}&property=P18&format=json"
        val body = get(url) ?: return null
        val claims = json.parseToJsonElement(body).jsonObject["claims"]
            ?.jsonObject?.get("P18")?.jsonArray ?: return null
        return claims.firstOrNull()?.jsonObject
            ?.get("mainsnak")?.jsonObject
            ?.get("datavalue")?.jsonObject
            ?.get("value")?.jsonPrimitive?.contentOrNull
    }

    private fun commonsPhoto(fileName: String): LicensedPhoto? {
        val url = "https://commons.wikimedia.org/w/api.php?action=query" +
            "&format=json&prop=imageinfo&iiprop=url%7Cextmetadata" +
            "&iiurlwidth=1024&titles=" + encode("File:$fileName")
        val body = try {
            get(url)
        } catch (e: Exception) {
            null
        } ?: return null
        val pages = json.parseToJsonElement(body).jsonObject["query"]
            ?.jsonObject?.get("pages")?.jsonObject ?: return null
        val page = pages.values.firstOrNull()?.jsonObject ?: return null
        if (page.containsKey("missing")) return null
        val info = page["imageinfo"]?.jsonArray
            ?.firstOrNull()?.jsonObject ?: return null
        val metadata = info["extmetadata"]?.jsonObject
        fun meta(key: String): String = WikipediaText.stripHtml(
            metadata?.get(key)?.jsonObject
                ?.get("value")?.jsonPrimitive?.contentOrNull
        )
        val license = meta("LicenseShortName")
        // Never display a photo whose licence we could not read.
        if (license.isBlank()) return null
        val imageUrl = info["thumburl"]?.jsonPrimitive?.contentOrNull
            ?: info["url"]?.jsonPrimitive?.contentOrNull
            ?: return null
        val author = meta("Artist").ifBlank { meta("Credit") }
        val filePageUrl = info["descriptionurl"]
            ?.jsonPrimitive?.contentOrNull
            ?: "https://commons.wikimedia.org/wiki/File:" +
            fileName.replace(' ', '_')
        return LicensedPhoto(
            imageUrl = imageUrl,
            filePageUrl = filePageUrl,
            author = author,
            license = license
        )
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** GET returning the body, null on HTTP 404, throwing on other errors. */
    private fun get(url: String): String? {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            return response.body?.string()
        }
    }
}
