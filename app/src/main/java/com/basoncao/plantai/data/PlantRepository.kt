package com.basoncao.plantai.data

import com.basoncao.plantai.feature.care.CareScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class PlantRepository(private val db: PlantDatabase) {

    val identifications: Flow<List<IdentificationEntity>> =
        db.identificationDao().observeAll()
    val recentIdentifications: Flow<List<IdentificationEntity>> =
        db.identificationDao().observeRecent(5)
    val gardenPlants: Flow<List<GardenPlantEntity>> = db.gardenDao().observePlants()
    val pendingCareTasks: Flow<List<CareTaskEntity>> = db.gardenDao().observePendingTasks()
    val favorites: Flow<List<FavoriteEntity>> = db.favoriteDao().observeAll()

    fun isFavorite(scientificName: String): Flow<Boolean> =
        db.favoriteDao().observeIsFavorite(scientificName)

    suspend fun saveIdentification(item: IdentificationEntity): Long =
        db.identificationDao().insert(item)

    suspend fun deleteIdentification(item: IdentificationEntity) =
        db.identificationDao().delete(item)

    suspend fun toggleFavorite(
        scientificName: String,
        commonName: String?,
        family: String?,
        gbifKey: Long?,
        makeFavorite: Boolean
    ) {
        if (makeFavorite) {
            db.favoriteDao().insert(
                FavoriteEntity(
                    scientificName = scientificName,
                    commonName = commonName,
                    family = family,
                    gbifKey = gbifKey,
                    addedAt = System.currentTimeMillis()
                )
            )
        } else {
            db.favoriteDao().deleteByName(scientificName)
        }
    }

    suspend fun addGardenPlant(plant: GardenPlantEntity): Long {
        val now = System.currentTimeMillis()
        val id = db.gardenDao().insertPlant(plant.copy(addedAt = now))
        db.gardenDao().insertTask(
            CareTaskEntity(
                plantId = id, type = "water",
                dueAt = CareScheduler.nextDue(plant.lastWateredAt, plant.waterIntervalDays, now)
            )
        )
        db.gardenDao().insertTask(
            CareTaskEntity(
                plantId = id, type = "fertilize",
                dueAt = CareScheduler.nextDue(
                    plant.lastFertilizedAt, plant.fertilizeIntervalDays, now
                )
            )
        )
        return id
    }

    suspend fun updateGardenPlant(plant: GardenPlantEntity) =
        db.gardenDao().updatePlant(plant)

    suspend fun deleteGardenPlant(plant: GardenPlantEntity) {
        db.gardenDao().deleteTasksForPlant(plant.id)
        db.gardenDao().deletePlant(plant)
    }

    /** Marks a care task done, updates the plant and schedules the next one. */
    suspend fun completeCareTask(task: CareTaskEntity, plant: GardenPlantEntity) {
        val now = System.currentTimeMillis()
        db.gardenDao().updateTask(task.copy(doneAt = now))
        val updated = when (task.type) {
            "water" -> plant.copy(lastWateredAt = now)
            else -> plant.copy(lastFertilizedAt = now)
        }
        db.gardenDao().updatePlant(updated)
        val interval = if (task.type == "water") updated.waterIntervalDays
        else updated.fertilizeIntervalDays
        db.gardenDao().insertTask(
            CareTaskEntity(
                plantId = plant.id, type = task.type,
                dueAt = CareScheduler.nextDue(now, interval, now)
            )
        )
    }

    suspend fun identificationsSnapshot(): List<IdentificationEntity> =
        identifications.first()

    suspend fun gardenSnapshot(): List<GardenPlantEntity> = gardenPlants.first()

    suspend fun favoritesSnapshot(): List<FavoriteEntity> = favorites.first()

    suspend fun dueCareTasks(until: Long): List<CareTaskEntity> =
        db.gardenDao().pendingTasksUntil(until)
}
