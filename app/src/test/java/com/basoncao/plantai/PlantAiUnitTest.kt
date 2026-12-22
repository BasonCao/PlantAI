package com.basoncao.plantai

import com.basoncao.plantai.ai.ImageQuality
import com.basoncao.plantai.ai.ModelManifest
import com.basoncao.plantai.ai.Sha256
import com.basoncao.plantai.data.BackupCodec
import com.basoncao.plantai.data.ErrorLog
import com.basoncao.plantai.data.KeyStatus
import com.basoncao.plantai.data.KeyStatusKind
import com.basoncao.plantai.data.KeyStatusLogic
import com.basoncao.plantai.data.BackupFavorite
import com.basoncao.plantai.data.PlantAiBackup
import com.basoncao.plantai.feature.care.CareScheduler
import com.basoncao.plantai.feature.encyclopedia.CommonNames
import com.basoncao.plantai.feature.encyclopedia.SpeciesDetailRouting
import com.basoncao.plantai.feature.encyclopedia.VietnameseNameSource
import com.basoncao.plantai.feature.encyclopedia.VietnameseNames
import com.basoncao.plantai.network.GbifVernacularName
import com.basoncao.plantai.network.GbifSpecies
import com.basoncao.plantai.feature.identification.ImageMath
import com.basoncao.plantai.network.GbifSearchResponse
import com.basoncao.plantai.feature.update.AppVersion
import com.basoncao.plantai.feature.update.ReleaseCandidate
import com.basoncao.plantai.feature.update.ReleaseSelector
import com.basoncao.plantai.network.GeminiTranslation
import com.basoncao.plantai.network.InatLicenses
import com.basoncao.plantai.network.PerenualCare
import com.basoncao.plantai.network.PlantNetResponse
import com.basoncao.plantai.network.PlantNetService
import com.basoncao.plantai.network.WikipediaText
import com.basoncao.plantai.ui.components.LazyKeys
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import org.junit.Assert.assertFalse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlantAiUnitTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun resizeNeverUpscalesAndCapsLongestSide() {
        assertEquals(800 to 600, ImageMath.resizedDimensions(800, 600, 1280))
        assertEquals(1280 to 960, ImageMath.resizedDimensions(4000, 3000, 1280))
        assertEquals(960 to 1280, ImageMath.resizedDimensions(3000, 4000, 1280))
    }

    @Test
    fun sampleSizeIsPowerOfTwo() {
        assertEquals(1, ImageMath.sampleSize(1000, 1000, 1280))
        assertEquals(2, ImageMath.sampleSize(4000, 3000, 1280))
    }

    @Test
    fun careScheduleStepsForward() {
        val day = CareScheduler.DAY_MS
        assertEquals(3 * day, CareScheduler.nextDue(null, 3, 0))
        assertEquals(6 * day, CareScheduler.nextDue(0, 3, 4 * day))
        assertTrue(CareScheduler.isDue(5 * day, 5 * day))
        assertEquals(-2L, CareScheduler.daysUntil(3 * day, 5 * day))
    }

    @Test
    fun sha256KnownVectorAndFileMatch() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.hex("abc".toByteArray())
        )
        val file = File.createTempFile("plantai", ".bin")
        try {
            file.writeText("abc")
            assertTrue(Sha256.matches(file, Sha256.hex("abc".toByteArray())))
        } finally {
            file.delete()
        }
    }

    @Test
    fun plantNetResponseParses() {
        val body = """
            {"bestMatch":"Monstera deliciosa Liebm.","remainingIdentificationRequests":499,
             "results":[{"score":0.91,"species":{
               "scientificNameWithoutAuthor":"Monstera deliciosa",
               "scientificNameAuthorship":"Liebm.",
               "genus":{"scientificNameWithoutAuthor":"Monstera"},
               "family":{"scientificNameWithoutAuthor":"Araceae"},
               "commonNames":["Swiss cheese plant"],
               "scientificName":"Monstera deliciosa Liebm."},
               "gbif":{"id":"2868137"}}]}
        """.trimIndent()
        val parsed = json.decodeFromString<PlantNetResponse>(body)
        assertEquals(1, parsed.results.size)
        assertEquals("Monstera deliciosa", parsed.results[0].species.scientificNameWithoutAuthor)
        assertEquals("Araceae", parsed.results[0].species.family.scientificNameWithoutAuthor)
        assertEquals(499, parsed.remainingIdentificationRequests)
    }

    @Test
    fun plantNetServiceAnnotationsAreValid() {
        // validateEagerly parses every method annotation at create() time,
        // so a malformed @Part (e.g. unnamed RequestBody list, the alpha09
        // identification crash) fails here in CI instead of on device.
        // No network call is made.
        val service = Retrofit.Builder()
            .baseUrl("https://my-api.plantnet.org/")
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .validateEagerly(true)
            .build()
            .create(PlantNetService::class.java)
        assertNotNull(service)
    }

    @Test
    fun gbifSearchParses() {
        val body = """
            {"count":1,"results":[{"key":2868137,"scientificName":"Monstera deliciosa Liebm.",
             "canonicalName":"Monstera deliciosa","rank":"SPECIES","family":"Araceae",
             "genus":"Monstera","taxonomicStatus":"ACCEPTED","synonym":false}]}
        """.trimIndent()
        val parsed = json.decodeFromString<GbifSearchResponse>(body)
        assertEquals(2868137L, parsed.results[0].id)
        assertEquals("Monstera deliciosa", parsed.results[0].displayName)
    }

    @Test
    fun modelManifestParses() {
        val body = """
            {"models":[{"id":"leaf-disease","name":"Leaf disease","version":"1.0.0",
             "task":"disease-triage","url":"https://example.org/model.tflite",
             "sha256":"abc","sizeBytes":123,"license":"Apache-2.0",
             "labels":["healthy","unknown"]}]}
        """.trimIndent()
        val parsed = json.decodeFromString<ModelManifest>(body)
        assertEquals("disease-triage", parsed.models[0].task)
        assertEquals(listOf("healthy", "unknown"), parsed.models[0].labels)
    }

    @Test
    fun backupRoundTripExcludesSecretsByDesign() {
        val backup = PlantAiBackup(
            exportedAt = 123L,
            favorites = listOf(
                BackupFavorite("Monstera deliciosa", "Trầu bà lá xẻ", "Araceae", 2868137L, 1L)
            )
        )
        val encoded = BackupCodec.encode(backup)
        assertTrue(!encoded.contains("apiKey", ignoreCase = true))
        val decoded = BackupCodec.decode(encoded)
        assertEquals(1, decoded.favorites.size)
        assertEquals("Monstera deliciosa", decoded.favorites[0].scientificName)
    }

    @Test
    fun updateVersionComparison() {
        assertTrue(AppVersion.isNewer("v1.0.0-alpha04", "1.0.0-alpha03"))
        assertTrue(AppVersion.isNewer("v1.0.0", "1.0.0-alpha09"))
        assertTrue(AppVersion.isNewer("v1.1.0-alpha01", "1.0.0"))
        assertFalse(AppVersion.isNewer("v1.0.0-alpha03", "1.0.0-alpha03"))
        assertFalse(AppVersion.isNewer("v1.0.0-alpha02", "1.0.0-alpha03"))
        assertFalse(AppVersion.isNewer("not-a-version", "1.0.0"))
    }

    @Test
    fun updateReleaseSelectionIncludesPrereleases() {
        fun candidate(tag: String, draft: Boolean = false, apk: Boolean = true) =
            ReleaseCandidate(
                tag = tag,
                name = "PlantAI $tag",
                notes = "",
                draft = draft,
                apkUrl = if (apk) "https://example.invalid/PlantAI-$tag.apk" else null,
                apkName = if (apk) "PlantAI-$tag.apk" else "",
                apkSizeBytes = 1_000,
                checksumUrl = "https://example.invalid/SHA256SUMS.txt"
            )
        // Newest pre-release wins over the installed alpha and older releases.
        val picked = ReleaseSelector.select(
            listOf(
                candidate("v1.0.0-alpha07"),
                candidate("v1.0.0-alpha09"),
                candidate("v1.0.0-alpha08")
            ),
            currentVersion = "1.0.0-alpha07"
        )
        assertEquals("v1.0.0-alpha09", picked?.tag)
        // Drafts and releases without an .apk are skipped.
        val skipped = ReleaseSelector.select(
            listOf(
                candidate("v1.0.0-alpha10", draft = true),
                candidate("v1.0.0-alpha09", apk = false),
                candidate("v1.0.0-alpha08")
            ),
            currentVersion = "1.0.0-alpha07"
        )
        assertEquals("v1.0.0-alpha08", skipped?.tag)
        // Nothing newer than the installed build -> up to date.
        assertNull(
            ReleaseSelector.select(
                listOf(candidate("v1.0.0-alpha09"), candidate("v1.0.0-alpha08")),
                currentVersion = "1.0.0-alpha09"
            )
        )
        assertNull(ReleaseSelector.select(emptyList(), currentVersion = "1.0.0-alpha09"))
    }

    @Test
    fun imageQualityFlagsDarkAndBlurry() {
        val dark = IntArray(100) { 5 }
        assertNotNull(ImageQuality.qualityProblem(dark, 10, 10))
        val flat = IntArray(100) { 128 }
        assertNotNull(ImageQuality.qualityProblem(flat, 10, 10))
        val checker = IntArray(100) { i -> if ((i / 10 + i % 10) % 2 == 0) 40 else 210 }
        assertNull(ImageQuality.qualityProblem(checker, 10, 10))
    }

    @Test
    fun commonNameNormalizeStripsVietnameseDiacritics() {
        assertEquals("luoi ho", CommonNames.normalize("Lưỡi Hổ"))
        assertEquals("luoi ho", CommonNames.normalize("  lưỡi   hổ "))
        assertEquals("dinh lang", CommonNames.normalize("Đinh lăng"))
        assertEquals("trau ba la xe", CommonNames.normalize("Trầu bà lá xẻ"))
    }

    @Test
    fun commonNameMatchResolvesVietnameseNames() {
        val luoiHo = CommonNames.match("lưỡi hổ")
        assertTrue(luoiHo.isNotEmpty())
        assertEquals("Lưỡi hổ", luoiHo.first().entry.commonName)
        assertEquals(
            "Dracaena trifasciata",
            luoiHo.first().entry.scientificNames.first()
        )
        // Without diacritics and with a leading "cây" it still matches.
        assertEquals(
            "Dracaena trifasciata",
            CommonNames.match("luoi ho").first().entry.scientificNames.first()
        )
        assertEquals(
            "Dracaena trifasciata",
            CommonNames.match("cây lưỡi hổ").first().entry.scientificNames.first()
        )
        assertEquals(
            "Zamioculcas zamiifolia",
            CommonNames.match("cây kim tiền").first().entry.scientificNames.first()
        )
        assertEquals(
            "Monstera deliciosa",
            CommonNames.match("trầu bà lá xẻ").first().entry.scientificNames.first()
        )
        // Exact "trầu bà" ranks above the longer "trầu bà lá xẻ".
        assertEquals(
            "Epipremnum aureum",
            CommonNames.match("trầu bà").first().entry.scientificNames.first()
        )
        // Alias without diacritics.
        assertEquals(
            "Aloe vera",
            CommonNames.match("lo hoi").first().entry.scientificNames.first()
        )
        assertTrue(CommonNames.match("xyzabc").isEmpty())
        assertTrue(CommonNames.entries.size >= 120)
        assertTrue(CommonNames.entries.all { it.scientificNames.isNotEmpty() })
    }

    @Test
    fun vietnameseNameReverseLookupAndSourcePriority() {
        // Dictionary reverse lookup, incl. synonym and authorship.
        assertEquals(
            "Kiều hùng đầu đỏ",
            CommonNames.reverseLookup(
                listOf("Calliandra haematocephala Hassk.")
            )
        )
        assertEquals(
            "Bớp bớp",
            CommonNames.reverseLookup(listOf("Chromolaena odorata"))
        )
        assertEquals(
            "Trầu bà vàng",
            CommonNames.reverseLookup(listOf("Epipremnum aureum"))
        )
        assertEquals(
            "Lưỡi hổ",
            CommonNames.reverseLookup(listOf("Sansevieria trifasciata"))
        )
        // Genus-only dictionary entries are not claimed for a species.
        assertNull(
            CommonNames.reverseLookup(listOf("Aglaonema pictum"))
        )
        // Dictionary wins over GBIF and Wikipedia.
        val dict = VietnameseNames.resolve(
            scientificNames = listOf("Epipremnum aureum"),
            gbifVernacularNames = listOf(
                GbifVernacularName("Tên GBIF", "vi")
            ),
            wikipediaLanguage = "vi",
            wikipediaTitle = "Trầu bà vàng"
        )
        assertEquals("Trầu bà vàng", dict?.name)
        assertEquals(VietnameseNameSource.DICTIONARY, dict?.source)
        // GBIF Vietnamese vernacular next; English names ignored.
        val gbif = VietnameseNames.resolve(
            scientificNames = listOf("Unknownia exemplaris"),
            gbifVernacularNames = listOf(
                GbifVernacularName("Example plant", "en"),
                GbifVernacularName("Cây ví dụ", "vie")
            )
        )
        assertEquals("Cây ví dụ", gbif?.name)
        assertEquals(VietnameseNameSource.GBIF, gbif?.source)
        // Vietnamese Wikipedia title last.
        val wiki = VietnameseNames.resolve(
            scientificNames = listOf("Unknownia exemplaris"),
            wikipediaLanguage = "vi",
            wikipediaTitle = "Cây ví dụ"
        )
        assertEquals("Cây ví dụ", wiki?.name)
        assertEquals(VietnameseNameSource.WIKIPEDIA, wiki?.source)
        // Scientific-name title / higher-taxon title / English article
        // never become a fake Vietnamese name.
        assertNull(
            VietnameseNames.resolve(
                scientificNames = listOf("Calliandra haematocephala"),
                wikipediaLanguage = "vi",
                wikipediaTitle = "Calliandra haematocephala"
            )?.takeIf { it.source == VietnameseNameSource.WIKIPEDIA }
        )
        assertNull(
            VietnameseNames.wikipediaVietnameseTitle(
                "vi", "Chi Calliandra", listOf("Calliandra haematocephala")
            )
        )
        assertNull(
            VietnameseNames.wikipediaVietnameseTitle(
                "en", "Red powder puff", listOf("Calliandra haematocephala")
            )
        )
        assertNull(
            VietnameseNames.resolve(
                scientificNames = listOf("Unknownia exemplaris")
            )
        )
    }

    @Test
    fun wikipediaAttributionStripsHtml() {
        assertEquals(
            "KENPEI",
            WikipediaText.stripHtml(
                "<a href=\"//commons.wikimedia.org/wiki/User:KENPEI\">KENPEI</a>"
            )
        )
        assertEquals(
            "Jane & John",
            WikipediaText.stripHtml("Jane &amp; <b>John</b>")
        )
        assertEquals("", WikipediaText.stripHtml(null))
        assertEquals(
            "Ảnh: KENPEI · CC BY-SA 3.0 · Wikimedia Commons",
            WikipediaText.attribution("KENPEI", "CC BY-SA 3.0")
        )
        assertEquals(listOf("vi", "en"), WikipediaText.languageOrder)
    }

    @Test
    fun commonsFileNameOnlyForCommonsImages() {
        assertEquals(
            "Snake plant.jpg",
            WikipediaText.commonsFileName(
                "https://thumb.wikimedia.org/wikipedia/commons/thumb/9/91/" +
                    "Snake_plant.jpg/330px-Snake_plant.jpg"
            )
        )
        assertEquals(
            "Sansevieria trifasciata1.jpg",
            WikipediaText.commonsFileName(
                "https://upload.wikimedia.org/wikipedia/commons/3/3d/" +
                    "Sansevieria_trifasciata1.jpg"
            )
        )
        // Local non-free uploads are not Commons files: never displayed.
        assertNull(
            WikipediaText.commonsFileName(
                "https://upload.wikimedia.org/wikipedia/en/a/ab/Fair_use.jpg"
            )
        )
        assertNull(WikipediaText.commonsFileName(null))
    }

    @Test
    fun inatLicenseFilterKeepsOpenLicensesOnly() {
        assertTrue(InatLicenses.isAllowed("cc0"))
        assertTrue(InatLicenses.isAllowed("cc-by"))
        assertTrue(InatLicenses.isAllowed("CC-BY-SA"))
        assertFalse(InatLicenses.isAllowed("cc-by-nc"))
        assertFalse(InatLicenses.isAllowed("cc-by-nc-sa"))
        assertFalse(InatLicenses.isAllowed("cc-by-nd"))
        assertFalse(InatLicenses.isAllowed(null))
        assertFalse(InatLicenses.isAllowed(""))
        assertEquals("CC BY-SA", InatLicenses.label("cc-by-sa"))
    }

    @Test
    fun geminiTranslationOfferedOnlyForNonVietnamese() {
        assertTrue(GeminiTranslation.shouldOffer("en"))
        assertFalse(GeminiTranslation.shouldOffer("vi"))
        assertFalse(GeminiTranslation.shouldOffer("VI"))
        assertFalse(GeminiTranslation.shouldOffer(""))
        assertFalse(GeminiTranslation.shouldOffer(null))
    }

    @Test
    fun geminiCacheKeyDependsOnSpeciesAndText() {
        val a = GeminiTranslation.cacheKey("Dracaena trifasciata", "Hello")
        assertEquals(
            a,
            GeminiTranslation.cacheKey(" dracaena trifasciata ", "Hello")
        )
        assertFalse(
            a == GeminiTranslation.cacheKey("Dracaena trifasciata", "Hello!")
        )
        assertFalse(
            a == GeminiTranslation.cacheKey("Monstera deliciosa", "Hello")
        )
    }

    @Test
    fun geminiKeyRotationStartsAtLastGoodAndWraps() {
        assertEquals(listOf(0, 1, 2), GeminiTranslation.keyOrder(0, 3))
        assertEquals(listOf(2, 0, 1), GeminiTranslation.keyOrder(2, 3))
        // Stale index after keys were removed wraps safely.
        assertEquals(listOf(1, 0), GeminiTranslation.keyOrder(5, 2))
        assertEquals(listOf(0), GeminiTranslation.keyOrder(3, 1))
        assertEquals(emptyList<Int>(), GeminiTranslation.keyOrder(0, 0))
    }

    @Test
    fun geminiRotatesOnlyOnQuotaOrInvalidKey() {
        assertTrue(GeminiTranslation.shouldRotateKey(429))
        assertTrue(GeminiTranslation.shouldRotateKey(400))
        assertTrue(GeminiTranslation.shouldRotateKey(403))
        // Network/server/model errors must not burn the key list.
        assertFalse(GeminiTranslation.shouldRotateKey(404))
        assertFalse(GeminiTranslation.shouldRotateKey(500))
        assertFalse(GeminiTranslation.shouldRotateKey(503))
        assertTrue(
            GeminiTranslation.errorMessage(429).contains("hết lượt")
        )
        assertTrue(
            GeminiTranslation.errorMessage(403).contains("không hợp lệ")
        )
    }

    @Test
    fun geminiKeyMaskNeverRevealsKey() {
        assertEquals(
            "••••a1b2",
            GeminiTranslation.maskKey("example-gemini-key-a1b2")
        )
        assertEquals("••••", GeminiTranslation.maskKey("abc"))
        assertFalse(
            GeminiTranslation.maskKey("example-gemini-key-a1b2")
                .contains("example")
        )
    }

    @Test
    fun keyStatusLabelsAndSummary() {
        val fmt = { _: Long -> "14:05 17/12" }
        assertEquals(
            "Chưa dùng",
            KeyStatusLogic.label(KeyStatus(), fmt)
        )
        assertEquals(
            "Dùng tốt lần cuối lúc 14:05 17/12",
            KeyStatusLogic.label(
                KeyStatus(KeyStatusKind.OK, 123L), fmt
            )
        )
        assertEquals(
            "Lỗi: hết hạn mức lúc 14:05 17/12",
            KeyStatusLogic.label(
                KeyStatus(KeyStatusKind.RATE_LIMITED, 123L), fmt
            )
        )
        assertEquals(
            "Lỗi: key không hợp lệ lúc 14:05 17/12",
            KeyStatusLogic.label(
                KeyStatus(KeyStatusKind.INVALID, 123L), fmt
            )
        )
        assertEquals(
            "Lỗi: lỗi mạng lúc 14:05 17/12",
            KeyStatusLogic.label(
                KeyStatus(KeyStatusKind.NETWORK, 123L), fmt
            )
        )
        assertEquals(
            "Lỗi: lỗi máy chủ lúc 14:05 17/12",
            KeyStatusLogic.label(
                KeyStatus(KeyStatusKind.SERVER, 123L), fmt
            )
        )
        assertEquals(
            "Chưa nhập key",
            KeyStatusLogic.summary(0, emptyList(), "Chưa nhập key")
        )
        assertEquals(
            "Đã lưu 2 key",
            KeyStatusLogic.summary(
                2, listOf(KeyStatus(), KeyStatus()), "Chưa nhập key"
            )
        )
        assertEquals(
            "Đã lưu 2 key • dùng tốt",
            KeyStatusLogic.summary(
                2,
                listOf(KeyStatus(KeyStatusKind.OK, 1L), KeyStatus()),
                "Chưa nhập key"
            )
        )
        assertEquals(
            "Đã lưu 2 key • có key lỗi",
            KeyStatusLogic.summary(
                2,
                listOf(
                    KeyStatus(KeyStatusKind.OK, 1L),
                    KeyStatus(KeyStatusKind.INVALID, 2L)
                ),
                "Chưa nhập key"
            )
        )
        assertTrue(
            KeyStatusLogic.hasError(
                listOf(KeyStatus(KeyStatusKind.NETWORK, 1L))
            )
        )
        assertFalse(
            KeyStatusLogic.hasError(
                listOf(KeyStatus(), KeyStatus(KeyStatusKind.OK, 1L))
            )
        )
    }

    @Test
    fun keyStatusAlignEncodeDecode() {
        val ok = KeyStatus(KeyStatusKind.OK, 111L)
        val bad = KeyStatus(KeyStatusKind.RATE_LIMITED, 222L)
        // New keys start unused; deleted keys drop their status.
        assertEquals(
            listOf(ok, KeyStatus(), KeyStatus()),
            KeyStatusLogic.align(listOf(ok), 3)
        )
        assertEquals(
            listOf(ok),
            KeyStatusLogic.align(listOf(ok, bad), 1)
        )
        assertEquals(emptyList<KeyStatus>(), KeyStatusLogic.align(listOf(ok), 0))
        // Round-trip contains no key material.
        assertEquals(ok, KeyStatusLogic.decode(KeyStatusLogic.encode(ok)))
        assertEquals(KeyStatus(), KeyStatusLogic.decode(null))
        assertEquals(KeyStatus(), KeyStatusLogic.decode("garbage"))
        assertEquals(
            listOf(ok, KeyStatus(), bad),
            KeyStatusLogic.decodeList(
                KeyStatusLogic.encodeList(listOf(ok, KeyStatus(), bad))
            )
        )
        assertEquals(
            emptyList<KeyStatus>(), KeyStatusLogic.decodeList(null)
        )
        // HTTP code mapping for Gemini/Perenual key health.
        assertEquals(
            KeyStatusKind.RATE_LIMITED,
            GeminiTranslation.statusKind(429)
        )
        assertEquals(
            KeyStatusKind.INVALID, GeminiTranslation.statusKind(403)
        )
        assertEquals(
            KeyStatusKind.SERVER, GeminiTranslation.statusKind(503)
        )
        assertEquals(
            KeyStatusKind.INVALID, PerenualCare.statusKind(401)
        )
        assertEquals(
            KeyStatusKind.RATE_LIMITED, PerenualCare.statusKind(429)
        )
    }

    @Test
    fun perenualEnumTranslationToVietnamese() {
        assertEquals("Nắng trực tiếp", PerenualCare.sunlightVi("full sun"))
        assertEquals(
            "Bóng râm một phần", PerenualCare.sunlightVi("Part shade")
        )
        assertEquals(
            "Thường xuyên", PerenualCare.wateringVi("Frequent")
        )
        assertEquals("Ít", PerenualCare.wateringVi("minimum"))
        assertEquals("Trung bình", PerenualCare.careLevelVi("Medium"))
        assertEquals("Lâu năm", PerenualCare.cycleVi("Perennial"))
        assertEquals(
            "Thoát nước tốt", PerenualCare.soilVi("Well-drained")
        )
        // Unknown values stay as-is instead of being invented.
        assertEquals("Sandy Clay", PerenualCare.soilVi("Sandy Clay"))
        assertNull(PerenualCare.wateringVi(null))
        assertNull(PerenualCare.wateringVi("  "))
    }

    @Test
    fun perenualPremiumPlaceholdersAreMissingData() {
        assertNull(
            PerenualCare.cleanValue(
                "Upgrade to Premium to unlock this data"
            )
        )
        assertEquals(
            listOf("full sun"),
            PerenualCare.cleanList(
                listOf("full sun", "Premium only", "")
            )
        )
        assertNull(PerenualCare.sunlightVi("Upgrade to Supreme"))
    }

    @Test
    fun perenualMatchesExactScientificNameOnly() {
        assertTrue(
            PerenualCare.matchesSpecies(
                "Dracaena trifasciata",
                listOf("Dracaena trifasciata")
            )
        )
        assertTrue(
            PerenualCare.matchesSpecies(
                " dracaena  trifasciata ",
                listOf("Dracaena trifasciata")
            )
        )
        // Cultivar records never stand in for the plain species.
        assertFalse(
            PerenualCare.matchesSpecies(
                "Dracaena trifasciata",
                listOf("Dracaena trifasciata 'Laurentii'")
            )
        )
        // Near species are rejected.
        assertFalse(
            PerenualCare.matchesSpecies(
                "Brassavola nodosa",
                listOf("Brassavola cucullata")
            )
        )
        assertFalse(
            PerenualCare.matchesSpecies("Brassavola nodosa", emptyList())
        )
    }

    @Test
    fun perenualErrorMessages() {
        assertTrue(
            PerenualCare.errorMessage(429).contains("hết lượt")
        )
        assertTrue(
            PerenualCare.errorMessage(401).contains("không hợp lệ")
        )
        assertTrue(
            PerenualCare.errorMessage(403).contains("không hợp lệ")
        )
        assertTrue(
            PerenualCare.errorMessage(503).contains("Máy chủ")
        )
    }

    @Test
    fun speciesDetailRoutingGuards() {
        assertTrue(SpeciesDetailRouting.canOpen("Chromolaena odorata", null))
        assertTrue(SpeciesDetailRouting.canOpen(null, 3087725L))
        assertFalse(SpeciesDetailRouting.canOpen(null, null))
        assertFalse(SpeciesDetailRouting.canOpen("  ", 0L))
        assertFalse(SpeciesDetailRouting.canOpen("", -1L))
    }

    @Test
    fun speciesDetailPicksExactMatchOnly() {
        val results = listOf(
            GbifSpecies(key = 1L, canonicalName = "Chromolaena laevigata"),
            GbifSpecies(key = 3087725L, canonicalName = "Chromolaena odorata")
        )
        assertEquals(
            3087725L,
            SpeciesDetailRouting.pickExactMatch(
                results, " chromolaena odorata "
            )?.id
        )
        assertNull(
            SpeciesDetailRouting.pickExactMatch(results, "Scutellaria lateriflora")
        )
        assertNull(SpeciesDetailRouting.pickExactMatch(results, ""))
    }

    @Test
    fun errorLogSanitizesSecrets() {
        val dirty = "GET https://my-api.plantnet.org/v2/identify/all" +
            "?api-key=2b10secretvalue123456&lang=vi failed; " +
            "key=sk-abcdef0123456789abcdef0123456789 " +
            "Authorization: Bearer abcdef0123456789abcdef0123456789 " +
            "x-goog-api-key: AIzaSyD1234567890abcdefghijklmnopqrstuv"
        val clean = ErrorLog.sanitize(dirty)
        assertFalse(clean.contains("2b10secretvalue123456"))
        assertFalse(clean.contains("sk-abcdef"))
        assertFalse(clean.contains("AIzaSyD"))
        assertTrue(clean.contains("[đã che]"))
        // Normal text and species names survive untouched.
        assertEquals(
            "Lỗi mạng khi gọi GBIF cho Chromolaena odorata",
            ErrorLog.sanitize("Lỗi mạng khi gọi GBIF cho Chromolaena odorata")
        )
    }

    @Test
    fun errorLogRotationKeepsNewestWithinLimits() {
        val files = (1..7).map { index ->
            ErrorLog.LogFileInfo(
                name = "crash-$index.log",
                modified = index.toLong(),
                size = 100L
            )
        }
        // Keep newest 5 by count.
        assertEquals(
            listOf("crash-2.log", "crash-1.log"),
            ErrorLog.filesToDelete(files, maxFiles = 5, maxBytes = 10_000L)
        )
        // Byte cap drops older files even under the count cap.
        assertEquals(
            listOf("crash-4.log", "crash-3.log", "crash-2.log", "crash-1.log"),
            ErrorLog.filesToDelete(files, maxFiles = 10, maxBytes = 300L)
        )
        assertTrue(
            ErrorLog.filesToDelete(files.take(2), 5, 10_000L).isEmpty()
        )
    }

    @Test
    fun lazyKeysNeverCollideAcrossSectionsOrDuplicates() {
        // The alpha11 crash: garden plant id 1 and identification id 1 in
        // the same Home LazyColumn both used raw key "1".
        val garden = LazyKeys.unique("home-garden", listOf(1L, 2L))
        val recent = LazyKeys.unique("home-recent", listOf(1L, 2L))
        assertEquals(listOf("home-garden-1", "home-garden-2"), garden)
        assertEquals(listOf("home-recent-1", "home-recent-2"), recent)
        assertTrue((garden + recent).distinct().size == 4)
        // Duplicate identities inside one section get occurrence suffixes.
        assertEquals(
            listOf(
                "identify-candidate-Chromolaena odorata",
                "identify-candidate-Chromolaena odorata#2",
                "identify-candidate-Chromolaena odorata#3"
            ),
            LazyKeys.unique(
                "identify-candidate",
                List(3) { "Chromolaena odorata" }
            )
        )
        // Null / blank identities stay unique too.
        val blanks = LazyKeys.unique("explore-result", listOf(null, "", null))
        assertEquals(blanks.distinct().size, blanks.size)
    }

    @Test
    fun defaultModelIsPinnedAndLabelsTranslate() {
        val entry = com.basoncao.plantai.ai.DefaultModels.diseaseScreening
        assertEquals(64, entry.sha256.length)
        assertTrue(entry.url.startsWith("https://huggingface.co/"))
        assertEquals(listOf("healthy", "problem"), entry.labels)
        assertEquals(
            "Lá có vẻ khỏe",
            com.basoncao.plantai.ai.DiseaseTriage.vietnameseLabel("healthy")
        )
        assertTrue(
            com.basoncao.plantai.ai.DiseaseTriage.vietnameseLabel("problem")
                .contains("chưa xác định bệnh")
        )
    }
}
