package com.civicos.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class DtcHistoryDao {
    @Query("SELECT * FROM dtc_history ORDER BY lastSeenMs DESC")
    abstract fun observeAll(): Flow<List<DtcHistoryEntity>>

    @Query("SELECT * FROM dtc_history WHERE code = :code AND kind = :kind AND simulated = :simulated LIMIT 1")
    abstract suspend fun find(code: String, kind: String, simulated: Boolean): DtcHistoryEntity?

    @Insert
    abstract suspend fun insert(entity: DtcHistoryEntity): Long

    @Update
    abstract suspend fun update(entity: DtcHistoryEntity)

    @Transaction
    open suspend fun recordSeen(code: String, kind: String, simulated: Boolean, nowMs: Long) {
        val existing = find(code, kind, simulated)
        if (existing == null) {
            insert(
                DtcHistoryEntity(
                    code = code, kind = kind, firstSeenMs = nowMs, lastSeenMs = nowMs,
                    occurrences = 1, simulated = simulated,
                ),
            )
        } else {
            update(existing.copy(lastSeenMs = nowMs, occurrences = existing.occurrences + 1))
        }
    }

    @Query("DELETE FROM dtc_history WHERE simulated = 1")
    abstract suspend fun deleteSimulated()
}

@Dao
interface VoltageSampleDao {
    @Insert
    suspend fun insert(sample: VoltageSampleEntity)

    @Query("SELECT * FROM voltage_samples WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    fun observeSince(sinceMs: Long): Flow<List<VoltageSampleEntity>>

    @Query("DELETE FROM voltage_samples WHERE timestampMs < :beforeMs")
    suspend fun deleteOlderThan(beforeMs: Long)
}

@Dao
interface AnomalyEventDao {
    @Insert
    suspend fun insert(event: AnomalyEventEntity)

    @Query("SELECT * FROM anomaly_events ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<AnomalyEventEntity>>

    @Query("DELETE FROM anomaly_events WHERE timestampMs < :beforeMs")
    suspend fun deleteOlderThan(beforeMs: Long)
}

@Dao
interface TripDao {
    @Insert
    suspend fun insert(trip: TripEntity): Long

    @Query("SELECT * FROM trips ORDER BY startMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<TripEntity>>

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM trips WHERE simulated = 1")
    suspend fun deleteSimulated()

    /** Km de los viajes reales (no simulados) terminados después de [sinceMs]. */
    @Query("SELECT COALESCE(SUM(distanceKm), 0) FROM trips WHERE simulated = 0 AND endMs > :sinceMs")
    fun observeRealKmSince(sinceMs: Long): Flow<Double>

    /** Distancias de los viajes reales que empezaron después de [sinceMs] (para detectar viajes cortos). */
    @Query("SELECT distanceKm FROM trips WHERE simulated = 0 AND startMs >= :sinceMs ORDER BY startMs DESC LIMIT 200")
    fun observeRealDistancesSince(sinceMs: Long): Flow<List<Double>>
}

@Dao
interface MaintenanceDao {
    @Insert
    suspend fun insertRecord(record: MaintenanceRecordEntity): Long

    @Query("SELECT * FROM maintenance_records ORDER BY dateMs DESC, id DESC")
    fun observeRecords(): Flow<List<MaintenanceRecordEntity>>

    @Query("DELETE FROM maintenance_records WHERE id = :id")
    suspend fun deleteRecord(id: Long)

    @Query("SELECT * FROM maintenance_intervals")
    fun observeIntervals(): Flow<List<MaintenanceIntervalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInterval(interval: MaintenanceIntervalEntity)

    @Query("DELETE FROM maintenance_intervals WHERE item = :item")
    suspend fun deleteInterval(item: String)
}
