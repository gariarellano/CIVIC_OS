package com.civicos.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dtc_history",
    indices = [Index(value = ["code", "kind", "simulated"], unique = true)],
)
data class DtcHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val kind: String,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val occurrences: Int,
    /** true si el código provino del simulador. */
    val simulated: Boolean,
)

@Entity(tableName = "voltage_samples", indices = [Index("timestampMs")])
data class VoltageSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val voltage: Double,
    val engineRunning: Boolean?,
    val simulated: Boolean,
)

@Entity(tableName = "anomaly_events", indices = [Index("timestampMs")])
data class AnomalyEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val type: String,
    val message: String,
    val simulated: Boolean,
)

/** Viaje terminado. [fuelLiters] es null si no hubo datos de MAF suficientes. */
@Entity(tableName = "trips", indices = [Index("startMs")])
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startMs: Long,
    val endMs: Long,
    val distanceKm: Double,
    val fuelLiters: Double?,
    val movingMs: Long,
    val idleMs: Long,
    val maxSpeedKmh: Double,
    /** Nombre de [com.civicos.core.model.DataSourceType]. */
    val source: String,
    val simulated: Boolean,
)
