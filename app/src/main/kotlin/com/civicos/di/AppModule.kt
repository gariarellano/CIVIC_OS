package com.civicos.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.civicos.core.common.ApplicationScope
import com.civicos.core.database.AnomalyEventDao
import com.civicos.core.database.CivicOsDatabase
import com.civicos.core.database.DtcHistoryDao
import com.civicos.core.database.MaintenanceDao
import com.civicos.core.database.TripDao
import com.civicos.core.database.VoltageSampleDao
import com.civicos.vehicle.obd.ObdCommunicationLog
import com.civicos.vehicle.simulator.SimulatedVehicleDataSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

private val Context.civicDataStore: DataStore<Preferences> by preferencesDataStore(name = "civic_os_preferences")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.civicDataStore

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CivicOsDatabase =
        Room.databaseBuilder(context, CivicOsDatabase::class.java, "civic_os.db")
            .addMigrations(CivicOsDatabase.MIGRATION_1_2, CivicOsDatabase.MIGRATION_2_3)
            .build()

    @Provides fun provideDtcHistoryDao(db: CivicOsDatabase): DtcHistoryDao = db.dtcHistoryDao()
    @Provides fun provideVoltageSampleDao(db: CivicOsDatabase): VoltageSampleDao = db.voltageSampleDao()
    @Provides fun provideAnomalyEventDao(db: CivicOsDatabase): AnomalyEventDao = db.anomalyEventDao()
    @Provides fun provideTripDao(db: CivicOsDatabase): TripDao = db.tripDao()
    @Provides fun provideMaintenanceDao(db: CivicOsDatabase): MaintenanceDao = db.maintenanceDao()

    @Provides
    @Singleton
    fun provideObdLog(): ObdCommunicationLog = ObdCommunicationLog()

    @Provides
    @Singleton
    fun provideSimulator(@ApplicationScope scope: CoroutineScope): SimulatedVehicleDataSource =
        SimulatedVehicleDataSource(scope)
}
