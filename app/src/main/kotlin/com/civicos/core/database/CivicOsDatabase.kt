package com.civicos.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DtcHistoryEntity::class, VoltageSampleEntity::class, AnomalyEventEntity::class, TripEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class CivicOsDatabase : RoomDatabase() {
    abstract fun dtcHistoryDao(): DtcHistoryDao
    abstract fun voltageSampleDao(): VoltageSampleDao
    abstract fun anomalyEventDao(): AnomalyEventDao
    abstract fun tripDao(): TripDao

    companion object {
        /** v0.3: agrega la tabla de viajes sin borrar el historial existente. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `trips` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, " +
                        "`distanceKm` REAL NOT NULL, `fuelLiters` REAL, " +
                        "`movingMs` INTEGER NOT NULL, `idleMs` INTEGER NOT NULL, " +
                        "`maxSpeedKmh` REAL NOT NULL, `source` TEXT NOT NULL, `simulated` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trips_startMs` ON `trips` (`startMs`)")
            }
        }
    }
}
