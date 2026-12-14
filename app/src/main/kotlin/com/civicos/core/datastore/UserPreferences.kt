package com.civicos.core.datastore

import com.civicos.core.model.DistanceUnit
import com.civicos.core.model.PressureUnit
import com.civicos.core.model.SpeedUnit
import com.civicos.core.model.TemperatureUnit
import com.civicos.core.model.UnitPreferences

enum class ThemeMode(val label: String) { DARK("Oscuro"), LIGHT("Claro"), SYSTEM("Sistema") }

enum class DataSourceMode(val label: String) {
    SIMULATOR("Simulador"),
    OBD_BLUETOOTH("Escáner OBD2 (Bluetooth o USB)"),
}

data class UserPreferences(
    val units: UnitPreferences = UnitPreferences(),
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dataSourceMode: DataSourceMode = DataSourceMode.SIMULATOR,
    val obdAdapterAddress: String? = null,
    val obdAdapterName: String? = null,
    val obdFastPollMs: Long = 250L,
    val obdAutoReconnect: Boolean = true,
    /** Umbral de alerta de voltaje con motor apagado. */
    val lowVoltageAlert: Double = 12.0,
    /** Animaciones del tablero (se pueden apagar si el estéreo va lento). */
    val animationsEnabled: Boolean = true,
    /** Litros del tanque lleno, para estimar litros y autonomía a partir del %. */
    val tankLiters: Double = 47.0,
    /** Abrir Civic OS cuando el estéreo termina de encender. */
    val autostartOnBoot: Boolean = true,
) {
    companion object {
        val POLL_OPTIONS_MS = listOf(250L, 500L, 1000L)
        val LOW_VOLTAGE_OPTIONS = listOf(11.8, 12.0, 12.2)
        val TANK_OPTIONS = listOf(40.0, 45.0, 47.0, 50.0)
        val DEFAULT = UserPreferences()

        fun speedUnitOf(name: String?) = SpeedUnit.entries.firstOrNull { it.name == name } ?: SpeedUnit.KMH
        fun temperatureUnitOf(name: String?) = TemperatureUnit.entries.firstOrNull { it.name == name } ?: TemperatureUnit.CELSIUS
        fun pressureUnitOf(name: String?) = PressureUnit.entries.firstOrNull { it.name == name } ?: PressureUnit.PSI
        fun distanceUnitOf(name: String?) = DistanceUnit.entries.firstOrNull { it.name == name } ?: DistanceUnit.KILOMETERS
    }
}
