package com.civicos.core.model

import java.util.Locale
import kotlin.math.roundToInt

enum class SpeedUnit(val symbol: String) { KMH("km/h"), MPH("mph") }
enum class TemperatureUnit(val symbol: String) { CELSIUS("°C"), FAHRENHEIT("°F") }
enum class PressureUnit(val symbol: String) { PSI("PSI"), KPA("kPa"), BAR("bar") }
enum class DistanceUnit(val symbol: String) { KILOMETERS("km"), MILES("mi") }
enum class VolumeUnit(val symbol: String) { LITERS("L"), GALLONS_US("gal") }

data class UnitPreferences(
    val speed: SpeedUnit = SpeedUnit.KMH,
    val temperature: TemperatureUnit = TemperatureUnit.CELSIUS,
    val pressure: PressureUnit = PressureUnit.PSI,
    val distance: DistanceUnit = DistanceUnit.KILOMETERS,
)

/** Conversión y formateo de unidades. Un valor nulo siempre se formatea como "N/D". */
object UnitFormatter {
    const val NOT_AVAILABLE = "N/D"
    private val locale: Locale = Locale.forLanguageTag("es-MX")

    fun convertSpeed(kmh: Double, unit: SpeedUnit): Double = when (unit) {
        SpeedUnit.KMH -> kmh
        SpeedUnit.MPH -> kmh / 1.609344
    }

    fun convertTemperature(celsius: Double, unit: TemperatureUnit): Double = when (unit) {
        TemperatureUnit.CELSIUS -> celsius
        TemperatureUnit.FAHRENHEIT -> celsius * 9.0 / 5.0 + 32.0
    }

    fun convertPressure(psi: Double, unit: PressureUnit): Double = when (unit) {
        PressureUnit.PSI -> psi
        PressureUnit.KPA -> psi * 6.894757
        PressureUnit.BAR -> psi * 0.0689476
    }

    fun convertDistance(km: Double, unit: DistanceUnit): Double = when (unit) {
        DistanceUnit.KILOMETERS -> km
        DistanceUnit.MILES -> km / 1.609344
    }

    fun speed(kmh: Double?, unit: SpeedUnit): String =
        kmh?.let { convertSpeed(it, unit).roundToInt().toString() } ?: NOT_AVAILABLE

    fun temperature(celsius: Double?, unit: TemperatureUnit, withSymbol: Boolean = true): String =
        celsius?.let {
            val v = convertTemperature(it, unit).roundToInt()
            if (withSymbol) "$v${unit.symbol}" else "$v"
        } ?: NOT_AVAILABLE

    fun pressure(psi: Double?, unit: PressureUnit): String = psi?.let {
        val v = convertPressure(it, unit)
        when (unit) {
            PressureUnit.PSI -> String.format(locale, "%.1f", v)
            PressureUnit.KPA -> v.roundToInt().toString()
            PressureUnit.BAR -> String.format(locale, "%.2f", v)
        }
    } ?: NOT_AVAILABLE

    fun distance(km: Double?, unit: DistanceUnit): String =
        km?.let { "${convertDistance(it, unit).roundToInt()} ${unit.symbol}" } ?: NOT_AVAILABLE

    fun voltage(volts: Double?): String =
        volts?.let { String.format(locale, "%.1f V", it) } ?: NOT_AVAILABLE

    fun percent(value: Double?): String = value?.let { "${it.roundToInt()} %" } ?: NOT_AVAILABLE

    fun rpm(value: Double?): String = value?.roundToInt()?.toString() ?: NOT_AVAILABLE

    /** Unidad de rendimiento: km/L con kilómetros, mpg (EE. UU.) con millas. */
    fun economyUnit(unit: DistanceUnit): String = if (unit == DistanceUnit.KILOMETERS) "km/L" else "mpg"

    fun economy(kmPerLiter: Double?, unit: DistanceUnit): String = kmPerLiter?.let {
        val v = if (unit == DistanceUnit.KILOMETERS) it else it * 2.352145
        String.format(locale, "%.1f", v)
    } ?: NOT_AVAILABLE

    /** Duración legible: "45 s", "12 min", "1 h 05 min". */
    fun duration(ms: Long?): String {
        if (ms == null || ms < 0) return NOT_AVAILABLE
        val totalSeconds = ms / 1000
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        return when {
            h > 0 -> String.format(locale, "%d h %02d min", h, m)
            m > 0 -> "$m min"
            else -> "$totalSeconds s"
        }
    }

    fun decimal(value: Double?, decimals: Int = 1, suffix: String = ""): String =
        value?.let { String.format(locale, "%.${decimals}f", it) + suffix } ?: NOT_AVAILABLE
}
