package fr.ibdjournal.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FlareDao : BulkDao<FlareEntity> {
    @Query("SELECT * FROM flares ORDER BY startEpochDay, id")
    fun observeAll(): Flow<List<FlareEntity>>

    @Query("SELECT * FROM flares")
    suspend fun getAll(): List<FlareEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(flare: FlareEntity): Long

    @Query("DELETE FROM flares WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM flares")
    suspend fun deleteAll()
}

@Dao
interface VaccinationDao : BulkDao<VaccinationEntity> {
    @Query("SELECT * FROM vaccinations ORDER BY dateEpochDay, id")
    fun observeAll(): Flow<List<VaccinationEntity>>

    @Query("SELECT * FROM vaccinations")
    suspend fun getAll(): List<VaccinationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(vaccination: VaccinationEntity): Long

    @Query("DELETE FROM vaccinations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM vaccinations")
    suspend fun deleteAll()
}

@Dao
interface SteroidCourseDao : BulkDao<SteroidCourseEntity> {
    @Query("SELECT * FROM steroid_courses ORDER BY startEpochDay, id")
    fun observeAll(): Flow<List<SteroidCourseEntity>>

    @Query("SELECT * FROM steroid_courses")
    suspend fun getAll(): List<SteroidCourseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(course: SteroidCourseEntity): Long

    @Query("DELETE FROM steroid_courses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM steroid_courses")
    suspend fun deleteAll()
}

@Dao
interface EmergencyDao {
    @Query("SELECT * FROM emergency_info WHERE id = ${EmergencyEntity.SINGLE_ID}")
    fun observe(): Flow<EmergencyEntity?>

    @Query("SELECT * FROM emergency_info WHERE id = ${EmergencyEntity.SINGLE_ID}")
    suspend fun get(): EmergencyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(info: EmergencyEntity)
}
