package com.basoncao.plantai

import com.basoncao.plantai.ai.ImageQuality
import com.basoncao.plantai.ai.ModelManifest
import com.basoncao.plantai.ai.Sha256
import com.basoncao.plantai.data.BackupCodec
import com.basoncao.plantai.data.BackupFavorite
import com.basoncao.plantai.data.PlantAiBackup
import com.basoncao.plantai.feature.care.CareScheduler
import com.basoncao.plantai.feature.identification.ImageMath
import com.basoncao.plantai.network.GbifSearchResponse
import com.basoncao.plantai.feature.update.AppVersion
import com.basoncao.plantai.network.PlantNetResponse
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
    fun imageQualityFlagsDarkAndBlurry() {
        val dark = IntArray(100) { 5 }
        assertNotNull(ImageQuality.qualityProblem(dark, 10, 10))
        val flat = IntArray(100) { 128 }
        assertNotNull(ImageQuality.qualityProblem(flat, 10, 10))
        val checker = IntArray(100) { i -> if ((i / 10 + i % 10) % 2 == 0) 40 else 210 }
        assertNull(ImageQuality.qualityProblem(checker, 10, 10))
    }
}
