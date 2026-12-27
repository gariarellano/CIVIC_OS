package com.civicos.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DtcHistoryEntity::class, VoltageSampleEntity::class, AnomalyEventEntity::class, TripEntity::class,
        MaintenanceRecordEntity::class, MaintenanceIntervalEntity::class],
    version = CivicOsDatabase.VERSION,
    exportSchema = false,
)
abstract class CivicOsDatabase : RoomDatabase() {
    abstract fun dtcHistoryDao(): DtcHistoryDao
    abstract fun voltageSampleDao(): VoltageSampleDao
    abstract fun anomalyEventDao(): AnomalyEventDao
    abstract fun tripDao(): TripDao
    abstract fun maintenanceDao(): MaintenanceDao

    companion object {
        const val VERSION = 3

        /** Igual para la base en uso y para revisar un respaldo: con todas las migraciones. */
        fun builder(context: Context, name: String): RoomDatabase.Builder<CivicOsDatabase> =
            Room.databaseBuilder(context, CivicOsDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3)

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

        /** v0.6: tablas de mantenimiento, sin tocar viajes ni historial. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `maintenance_records` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `item` TEXT NOT NULL, " +
                        "`dateMs` INTEGER NOT NULL, `odometerKm` REAL, `cost` REAL, `shop` TEXT)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_records_item` ON `maintenance_records` (`item`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_records_dateMs` ON `maintenance_records` (`dateMs`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `maintenance_intervals` (" +
                        "`item` TEXT NOT NULL, `km` INTEGER, `months` INTEGER, PRIMARY KEY(`item`))",
                )
            }
        }
    }
}
