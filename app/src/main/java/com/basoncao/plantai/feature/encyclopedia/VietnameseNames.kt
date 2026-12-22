package com.basoncao.plantai.feature.encyclopedia

import com.basoncao.plantai.network.GbifVernacularName
import java.util.concurrent.ConcurrentHashMap

/** Where a Vietnamese common name came from, shown as a small caption. */
enum class VietnameseNameSource(val label: String) {
    DICTIONARY("từ điển PlantAI"),
    GBIF("GBIF"),
    WIKIPEDIA("Wikipedia tiếng Việt")
}

data class VietnameseName(
    val name: String,
    val source: VietnameseNameSource
)

/**
 * Picks a trustworthy Vietnamese common name for a species, in order:
 * 1. the bundled [CommonNames] dictionary (reverse lookup by scientific
 *    name, including synonyms),
 * 2. GBIF vernacular names tagged Vietnamese (vi/vie),
 * 3. the Vietnamese Wikipedia article title when it is a real common
 *    name (not the scientific name itself, not a genus/family article).
 *
 * Returns null when no source has one — the UI then says so honestly
 * instead of machine-translating an English name into a fake Vietnamese
 * one. Results are cached in memory per scientific name, like the
 * other species sources; only settled answers are cached by callers.
 */
object VietnameseNames {

    private val cache = ConcurrentHashMap<String, VietnameseName>()

    fun cached(scientificName: String): VietnameseName? =
        cache[scientificName.trim().lowercase()]

    fun cache(scientificName: String, value: VietnameseName) {
        val key = scientificName.trim().lowercase()
        if (key.isNotBlank()) cache[key] = value
    }

    /** Dictionary-only lookup, instant and offline, for list cards. */
    fun fromDictionary(scientificNames: List<String>): VietnameseName? =
        CommonNames.reverseLookup(scientificNames)?.let {
            VietnameseName(it, VietnameseNameSource.DICTIONARY)
        }

    fun resolve(
        scientificNames: List<String>,
        gbifVernacularNames: List<GbifVernacularName> = emptyList(),
        wikipediaLanguage: String? = null,
        wikipediaTitle: String? = null
    ): VietnameseName? {
        fromDictionary(scientificNames)?.let { return it }
        gbifVietnamese(gbifVernacularNames)?.let {
            return VietnameseName(it, VietnameseNameSource.GBIF)
        }
        wikipediaVietnameseTitle(
            wikipediaLanguage, wikipediaTitle, scientificNames
        )?.let { return VietnameseName(it, VietnameseNameSource.WIKIPEDIA) }
        return null
    }

    /** First GBIF vernacular name explicitly tagged Vietnamese. */
    fun gbifVietnamese(
        vernacularNames: List<GbifVernacularName>
    ): String? = vernacularNames.firstOrNull { name ->
        name.vernacularName.isNotBlank() &&
            name.language.trim().lowercase() in
            setOf("vi", "vie", "vietnamese", "tiếng việt")
    }?.vernacularName?.trim()

    /**
     * Vietnamese Wikipedia title as a common name, or null when the
     * article is not Vietnamese, the title is just the scientific name
     * (e.g. "Calliandra haematocephala"), or it names a higher taxon
     * ("Chi …", "Họ …") rather than this species.
     */
    fun wikipediaVietnameseTitle(
        language: String?,
        title: String?,
        scientificNames: List<String>
    ): String? {
        if (language != "vi") return null
        var cleaned = title?.trim().orEmpty()
        if (cleaned.isBlank()) return null
        // Drop a trailing disambiguation parenthetical, e.g.
        // "Vạn niên thanh (thực vật)" -> "Vạn niên thanh".
        if (cleaned.endsWith(")") && cleaned.contains(" (")) {
            cleaned = cleaned.substringBeforeLast(" (").trim()
        }
        if (cleaned.isBlank()) return null
        val normalizedTitle = CommonNames.normalize(cleaned)
        val scientificNormalized = scientificNames
            .map { CommonNames.normalize(it) }
            .toSet()
        if (normalizedTitle in scientificNormalized) return null
        // A bare Latin binomial/genus title is not a Vietnamese name.
        val words = cleaned.split(' ')
        if (words.all { word ->
                word.all { it.code in 65..122 || it == '-' || it == '×' }
            }
        ) {
            return null
        }
        val firstWord = CommonNames.normalize(words.first())
        if (firstWord in setOf("chi", "ho", "bo", "lop", "nganh", "gioi")) {
            return null
        }
        return cleaned
    }
}
