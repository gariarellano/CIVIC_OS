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
    /** De fábrica espera el escáner: una app terminada no enseña datos inventados. */
    val dataSourceMode: DataSourceMode = DataSourceMode.OBD_BLUETOOTH,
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
    /** Modo Deportivo: sonido de turbo simulado (apagado de fábrica). */
    val sportSoundEnabled: Boolean = false,
    /** Volumen del turbo, 0..1. */
    val sportVolume: Double = 0.6,
    /** Presión máxima del turbo simulado, en psi. */
    val sportMaxBoostPsi: Double = 9.0,
    /** Sonidos propios elegidos por el usuario (content://), o null para el sintetizado. */
    val sportWhistleUri: String? = null,
    val sportBlowOffUri: String? = null,
    /** Muestra las herramientas para investigar el auto (PIDs, registro, simulador, laboratorio). */
    val technicalMode: Boolean = false,
) {
    companion object {
        val POLL_OPTIONS_MS = listOf(250L, 500L, 1000L)
        val LOW_VOLTAGE_OPTIONS = listOf(11.8, 12.0, 12.2)
        val TANK_OPTIONS = listOf(40.0, 45.0, 47.0, 50.0)
        val BOOST_OPTIONS = listOf(6.0, 9.0, 14.0)
        val DEFAULT = UserPreferences()

        fun speedUnitOf(name: String?) = SpeedUnit.entries.firstOrNull { it.name == name } ?: SpeedUnit.KMH
        fun temperatureUnitOf(name: String?) = TemperatureUnit.entries.firstOrNull { it.name == name } ?: TemperatureUnit.CELSIUS
        fun pressureUnitOf(name: String?) = PressureUnit.entries.firstOrNull { it.name == name } ?: PressureUnit.PSI
        fun distanceUnitOf(name: String?) = DistanceUnit.entries.firstOrNull { it.name == name } ?: DistanceUnit.KILOMETERS
    }
}
