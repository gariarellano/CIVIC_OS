package com.civicos.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [DtcHistoryEntity::class, VoltageSampleEntity::class, AnomalyEventEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class CivicOsDatabase : RoomDatabase() {
    abstract fun dtcHistoryDao(): DtcHistoryDao
    abstract fun voltageSampleDao(): VoltageSampleDao
    abstract fun anomalyEventDao(): AnomalyEventDao
}
