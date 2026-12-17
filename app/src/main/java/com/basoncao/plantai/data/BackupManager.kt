package com.basoncao.plantai.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * JSON backup of user data. Deliberately excludes the Pl@ntNet API key,
 * proxy/manifest settings and image binaries (only local paths are kept
 * as references, which may not exist on another device).
 */
@Serializable
data class BackupIdentification(
    val createdAt: Long,
    val organ: String,
    val topScientificName: String,
    val topCommonName: String? = null,
    val family: String? = null,
    val genus: String? = null,
    val confidence: Double,
    val provider: String,
    val candidatesJson: String = "[]"
)

@Serializable
data class BackupGardenPlant(
    val name: String,
    val scientificName: String? = null,
    val location: String? = null,
    val addedAt: Long,
    val waterIntervalDays: Int = 3,
    val fertilizeIntervalDays: Int = 30,
    val lastWateredAt: Long? = null,
    val lastFertilizedAt: Long? = null,
    val notes: String? = null
)

@Serializable
data class BackupFavorite(
    val scientificName: String,
    val commonName: String? = null,
    val family: String? = null,
    val gbifKey: Long? = null,
    val addedAt: Long
)

@Serializable
data class PlantAiBackup(
    val format: String = "plantai-backup",
    val version: Int = 1,
    val exportedAt: Long,
    val identifications: List<BackupIdentification> = emptyList(),
    val gardenPlants: List<BackupGardenPlant> = emptyList(),
    val favorites: List<BackupFavorite> = emptyList()
)

object BackupCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun encode(backup: PlantAiBackup): String = json.encodeToString(backup)

    fun decode(text: String): PlantAiBackup {
        val backup = json.decodeFromString<PlantAiBackup>(text)
        require(backup.format == "plantai-backup") {
            "File không phải bản sao lưu PlantAI."
        }
        require(backup.version in 1..1) {
            "Phiên bản sao lưu ${backup.version} chưa được hỗ trợ."
        }
        return backup
    }
}

class BackupManager(private val repository: PlantRepository) {

    suspend fun exportJson(
        identifications: List<IdentificationEntity>,
        plants: List<GardenPlantEntity>,
        favorites: List<FavoriteEntity>
    ): String = BackupCodec.encode(
        PlantAiBackup(
            exportedAt = System.currentTimeMillis(),
            identifications = identifications.map {
                BackupIdentification(
                    createdAt = it.createdAt,
                    organ = it.organ,
                    topScientificName = it.topScientificName,
                    topCommonName = it.topCommonName,
                    family = it.family,
                    genus = it.genus,
                    confidence = it.confidence,
                    provider = it.provider,
                    candidatesJson = it.candidatesJson
                )
            },
            gardenPlants = plants.map {
                BackupGardenPlant(
                    name = it.name,
                    scientificName = it.scientificName,
                    location = it.location,
                    addedAt = it.addedAt,
                    waterIntervalDays = it.waterIntervalDays,
                    fertilizeIntervalDays = it.fertilizeIntervalDays,
                    lastWateredAt = it.lastWateredAt,
                    lastFertilizedAt = it.lastFertilizedAt,
                    notes = it.notes
                )
            },
            favorites = favorites.map {
                BackupFavorite(
                    scientificName = it.scientificName,
                    commonName = it.commonName,
                    family = it.family,
                    gbifKey = it.gbifKey,
                    addedAt = it.addedAt
                )
            }
        )
    )

    /** Imports a backup, merging into existing data. Returns counts imported. */
    suspend fun importJson(text: String): Triple<Int, Int, Int> {
        val backup = BackupCodec.decode(text)
        backup.identifications.forEach {
            repository.saveIdentification(
                IdentificationEntity(
                    createdAt = it.createdAt,
                    organ = it.organ,
                    topScientificName = it.topScientificName,
                    topCommonName = it.topCommonName,
                    family = it.family,
                    genus = it.genus,
                    confidence = it.confidence,
                    provider = it.provider,
                    candidatesJson = it.candidatesJson
                )
            )
        }
        backup.gardenPlants.forEach {
            repository.addGardenPlant(
                GardenPlantEntity(
                    name = it.name,
                    scientificName = it.scientificName,
                    location = it.location,
                    addedAt = it.addedAt,
                    waterIntervalDays = it.waterIntervalDays,
                    fertilizeIntervalDays = it.fertilizeIntervalDays,
                    lastWateredAt = it.lastWateredAt,
                    lastFertilizedAt = it.lastFertilizedAt,
                    notes = it.notes
                )
            )
        }
        backup.favorites.forEach {
            repository.toggleFavorite(
                it.scientificName, it.commonName, it.family, it.gbifKey, true
            )
        }
        return Triple(
            backup.identifications.size,
            backup.gardenPlants.size,
            backup.favorites.size
        )
    }
}
