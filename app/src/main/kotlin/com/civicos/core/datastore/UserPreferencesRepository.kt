package com.civicos.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.civicos.core.model.DistanceUnit
import com.civicos.core.model.PressureUnit
import com.civicos.core.model.SpeedUnit
import com.civicos.core.model.TemperatureUnit
import com.civicos.core.model.UnitPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Persistencia local de preferencias mediante DataStore. */
@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val speedUnit = stringPreferencesKey("speed_unit")
        val temperatureUnit = stringPreferencesKey("temperature_unit")
        val pressureUnit = stringPreferencesKey("pressure_unit")
        val distanceUnit = stringPreferencesKey("distance_unit")
        val themeMode = stringPreferencesKey("theme_mode")
        val dataSource = stringPreferencesKey("data_source")
        val obdAddress = stringPreferencesKey("obd_address")
        val obdName = stringPreferencesKey("obd_name")
        val obdFastPoll = longPreferencesKey("obd_fast_poll_ms")
        val obdAutoReconnect = booleanPreferencesKey("obd_auto_reconnect")
        val lowVoltageAlert = doublePreferencesKey("low_voltage_alert")
        val animations = booleanPreferencesKey("animations_enabled")
        val tankLiters = doublePreferencesKey("tank_liters")
        val autostart = booleanPreferencesKey("autostart_on_boot")
        val sportSound = booleanPreferencesKey("sport_sound_enabled")
        val sportVolume = doublePreferencesKey("sport_volume")
        val sportBoost = doublePreferencesKey("sport_max_boost_psi")
        val sportWhistle = stringPreferencesKey("sport_whistle_uri")
        val sportBlowOff = stringPreferencesKey("sport_blowoff_uri")
        val technicalMode = booleanPreferencesKey("technical_mode")
    }

    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            UserPreferences(
                units = UnitPreferences(
                    speed = UserPreferences.speedUnitOf(p[Keys.speedUnit]),
                    temperature = UserPreferences.temperatureUnitOf(p[Keys.temperatureUnit]),
                    pressure = UserPreferences.pressureUnitOf(p[Keys.pressureUnit]),
                    distance = UserPreferences.distanceUnitOf(p[Keys.distanceUnit]),
                ),
                themeMode = ThemeMode.entries.firstOrNull { it.name == p[Keys.themeMode] } ?: ThemeMode.DARK,
                dataSourceMode = DataSourceMode.entries.firstOrNull { it.name == p[Keys.dataSource] }
                    ?: UserPreferences.DEFAULT.dataSourceMode,
                obdAdapterAddress = p[Keys.obdAddress],
                obdAdapterName = p[Keys.obdName],
                obdFastPollMs = p[Keys.obdFastPoll] ?: UserPreferences.DEFAULT.obdFastPollMs,
                obdAutoReconnect = p[Keys.obdAutoReconnect] ?: true,
                lowVoltageAlert = p[Keys.lowVoltageAlert] ?: UserPreferences.DEFAULT.lowVoltageAlert,
                animationsEnabled = p[Keys.animations] ?: true,
                tankLiters = p[Keys.tankLiters] ?: UserPreferences.DEFAULT.tankLiters,
                autostartOnBoot = p[Keys.autostart] ?: UserPreferences.DEFAULT.autostartOnBoot,
                sportSoundEnabled = p[Keys.sportSound] ?: false,
                sportVolume = p[Keys.sportVolume] ?: UserPreferences.DEFAULT.sportVolume,
                sportMaxBoostPsi = p[Keys.sportBoost] ?: UserPreferences.DEFAULT.sportMaxBoostPsi,
                sportWhistleUri = p[Keys.sportWhistle],
                sportBlowOffUri = p[Keys.sportBlowOff],
                technicalMode = p[Keys.technicalMode] ?: false,
            )
        }

    suspend fun setSpeedUnit(unit: SpeedUnit) = dataStore.edit { it[Keys.speedUnit] = unit.name }
    suspend fun setTemperatureUnit(unit: TemperatureUnit) = dataStore.edit { it[Keys.temperatureUnit] = unit.name }
    suspend fun setPressureUnit(unit: PressureUnit) = dataStore.edit { it[Keys.pressureUnit] = unit.name }
    suspend fun setDistanceUnit(unit: DistanceUnit) = dataStore.edit { it[Keys.distanceUnit] = unit.name }
    suspend fun setThemeMode(mode: ThemeMode) = dataStore.edit { it[Keys.themeMode] = mode.name }
    suspend fun setDataSourceMode(mode: DataSourceMode) = dataStore.edit { it[Keys.dataSource] = mode.name }
    suspend fun setObdFastPollMs(ms: Long) = dataStore.edit { it[Keys.obdFastPoll] = ms }
    suspend fun setObdAutoReconnect(enabled: Boolean) = dataStore.edit { it[Keys.obdAutoReconnect] = enabled }
    suspend fun setLowVoltageAlert(volts: Double) = dataStore.edit { it[Keys.lowVoltageAlert] = volts }
    suspend fun setAnimationsEnabled(enabled: Boolean) = dataStore.edit { it[Keys.animations] = enabled }
    suspend fun setTankLiters(liters: Double) = dataStore.edit { it[Keys.tankLiters] = liters }
    suspend fun setAutostartOnBoot(enabled: Boolean) = dataStore.edit { it[Keys.autostart] = enabled }
    suspend fun setTechnicalMode(enabled: Boolean) = dataStore.edit { it[Keys.technicalMode] = enabled }
    suspend fun setSportSoundEnabled(enabled: Boolean) = dataStore.edit { it[Keys.sportSound] = enabled }
    suspend fun setSportVolume(volume: Double) = dataStore.edit { it[Keys.sportVolume] = volume.coerceIn(0.0, 1.0) }
    suspend fun setSportMaxBoostPsi(psi: Double) = dataStore.edit { it[Keys.sportBoost] = psi }
    suspend fun setSportSound(whistle: Boolean, uri: String?) = dataStore.edit {
        val key = if (whistle) Keys.sportWhistle else Keys.sportBlowOff
        if (uri == null) it.remove(key) else it[key] = uri
    }

    suspend fun setObdAdapter(address: String, name: String?) = dataStore.edit {
        it[Keys.obdAddress] = address
        if (name != null) {
            it[Keys.obdName] = name
        } else {
            it.remove(Keys.obdName)
        }
    }

    /** App elegida por el usuario para cada acceso del dock ("paquete/actividad"). */
    val dockChoices: Flow<Map<String, String>> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            p.asMap().entries
                .filter { it.key.name.startsWith(DOCK_PREFIX) }
                .associate { it.key.name.removePrefix(DOCK_PREFIX) to it.value.toString() }
        }

    suspend fun setDockChoice(shortcut: String, appKey: String) =
        dataStore.edit { it[stringPreferencesKey(DOCK_PREFIX + shortcut)] = appKey }

    suspend fun clearDockChoices() = dataStore.edit { prefs ->
        prefs.asMap().keys.filter { it.name.startsWith(DOCK_PREFIX) }.map { it.name }.toList()
            .forEach { name -> prefs.remove(stringPreferencesKey(name)) }
    }

    private companion object {
        const val DOCK_PREFIX = "dock_"
    }
}
