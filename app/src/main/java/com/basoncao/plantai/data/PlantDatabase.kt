package com.basoncao.plantai.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "identifications")
data class IdentificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val organ: String,
    val imagePath: String? = null,
    val topScientificName: String,
    val topCommonName: String? = null,
    val family: String? = null,
    val genus: String? = null,
    val confidence: Double,
    val provider: String,
    /** JSON array of candidates as returned by the provider. */
    val candidatesJson: String = "[]"
)

@Entity(tableName = "garden_plants")
data class GardenPlantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val scientificName: String? = null,
    val location: String? = null,
    val addedAt: Long,
    val waterIntervalDays: Int = 3,
    val fertilizeIntervalDays: Int = 30,
    val lastWateredAt: Long? = null,
    val lastFertilizedAt: Long? = null,
    val notes: String? = null,
    val photoPath: String? = null
)

@Entity(tableName = "care_tasks")
data class CareTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantId: Long,
    /** "water" or "fertilize". */
    val type: String,
    val dueAt: Long,
    val doneAt: Long? = null
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val scientificName: String,
    val commonName: String? = null,
    val family: String? = null,
    val gbifKey: Long? = null,
    val addedAt: Long
)

@Dao
interface IdentificationDao {
    @Query("SELECT * FROM identifications ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<IdentificationEntity>>

    @Query("SELECT * FROM identifications ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<IdentificationEntity>>

    @Insert
    suspend fun insert(item: IdentificationEntity): Long

    @Delete
    suspend fun delete(item: IdentificationEntity)

    @Query("DELETE FROM identifications")
    suspend fun clear()
}

@Dao
interface GardenDao {
    @Query("SELECT * FROM garden_plants ORDER BY addedAt DESC")
    fun observePlants(): Flow<List<GardenPlantEntity>>

    @Insert
    suspend fun insertPlant(plant: GardenPlantEntity): Long

    @Update
    suspend fun updatePlant(plant: GardenPlantEntity)

    @Delete
    suspend fun deletePlant(plant: GardenPlantEntity)

    @Query("SELECT * FROM care_tasks WHERE doneAt IS NULL ORDER BY dueAt ASC")
    fun observePendingTasks(): Flow<List<CareTaskEntity>>

    @Query("SELECT * FROM care_tasks WHERE doneAt IS NULL AND dueAt <= :until ORDER BY dueAt ASC")
    suspend fun pendingTasksUntil(until: Long): List<CareTaskEntity>

    @Insert
    suspend fun insertTask(task: CareTaskEntity): Long

    @Update
    suspend fun updateTask(task: CareTaskEntity)

    @Query("DELETE FROM care_tasks WHERE plantId = :plantId")
    suspend fun deleteTasksForPlant(plantId: Long)
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE scientificName = :name)")
    fun observeIsFavorite(name: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE scientificName = :name")
    suspend fun deleteByName(name: String)
}

@Database(
    entities = [
        IdentificationEntity::class,
        GardenPlantEntity::class,
        CareTaskEntity::class,
        FavoriteEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PlantDatabase : RoomDatabase() {
    abstract fun identificationDao(): IdentificationDao
    abstract fun gardenDao(): GardenDao
    abstract fun favoriteDao(): FavoriteDao
}
