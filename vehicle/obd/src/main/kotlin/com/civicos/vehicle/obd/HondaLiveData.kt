package com.civicos.vehicle.obd

import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DtcKind
import com.civicos.core.model.DtcModule
import com.civicos.core.model.GearPosition
import com.civicos.core.model.HondaReading
import com.civicos.core.model.ModuleReadStatus
import com.civicos.core.model.VehicleSnapshot

/**
 * Bytes descubiertos en el Civic LX 2013 (26 de diciembre de 2026). Los índices
 * cuentan desde 0, después de 62 + identificador. Todo lo contesta la
 * computadora del motor (0E).
 */
object HondaLiveDecoder {
    const val LEVER_BRAKE = 0x2221
    const val AIR_CONDITIONING = 0x2610
    const val AC_PRESSURE = 0x2613
    const val TRANSMISSION_TEMP = 0x2201

    /** Pares (byte 13, byte 15). Una combinación que no esté aquí no se adivina. */
    private val levers = mapOf(
        (0x80 to 0x00) to GearPosition.PARK,
        (0x40 to 0x00) to GearPosition.REVERSE,
        (0x20 to 0x00) to GearPosition.NEUTRAL,
        (0x10 to 0x00) to GearPosition.DRIVE,
        (0x00 to 0x20) to GearPosition.THIRD,
        (0x00 to 0x10) to GearPosition.SECOND,
        (0x00 to 0x08) to GearPosition.FIRST,
    )

    /** Respuesta a 22 [did], o null si no es la respuesta positiva a esa consulta. */
    fun message(response: Elm327Response, did: Int): IsoTpFrames.SparseMessage? {
        val lines = (response as? Elm327Response.Data)?.lines ?: return null
        val m = IsoTpFrames.assembleSparse(lines, sender = "0E") ?: return null
        val matches = m.byteAt(0) == 0x62 && m.byteAt(1) == did shr 8 && m.byteAt(2) == did and 0xFF
        return if (matches) m else null
    }

    private fun IsoTpFrames.SparseMessage.data(index: Int): Int? = byteAt(index + 3)

    fun lever(m: IsoTpFrames.SparseMessage): GearPosition? {
        val main = m.data(13) ?: return null
        val low = m.data(15) ?: return null
        return levers[main to low]
    }

    fun brakePressed(m: IsoTpFrames.SparseMessage): Boolean? = m.data(25)?.let { it and 0x40 != 0 }

    fun acOn(m: IsoTpFrames.SparseMessage): Boolean? = when (m.data(32)) {
        0x00 -> false
        0x03 -> true
        else -> null
    }

    fun acPressureKpa(m: IsoTpFrames.SparseMessage): Double? {
        val hi = m.data(15) ?: return null
        val lo = m.data(16) ?: return null
        return ((hi shl 8) or lo).toDouble().takeIf { it in 1.0..4_000.0 }
    }

    fun transmissionTempC(m: IsoTpFrames.SparseMessage): Double? =
        // 00 y FF son los valores de "sin dato" más comunes.
        m.data(26)?.takeIf { it != 0x00 && it != 0xFF }?.let { it - 40.0 }?.takeIf { it <= 160.0 }
}

/**
 * Decide qué dato Honda toca pedir y hasta cuándo es válido cada uno. No hace
 * E/S: el sondeo le pregunta y le entrega las respuestas.
 */
class HondaLivePoller(private val clock: () -> Long) {
    private data class Reading<T>(val value: T, val atMs: Long)

    private var lever: Reading<GearPosition>? = null
    private var brake: Reading<Boolean>? = null
    private var acOn: Reading<Boolean>? = null
    private var acPressure: Reading<Double>? = null
    private var transmission: Reading<Double>? = null

    /** Fallas seguidas de cada dato y cuándo fue la última. */
    private val failures = mutableMapOf<Int, Reading<Int>>()
    private var turn = 0
    private var leverTurn = true

    /** Forma del encabezado: hay clones que sólo entienden una. Se queda la primera que funcione. */
    private var headerIndex = 0
    private var headerFailures = 0
    private var headerConfirmed = false
    val header: String get() = HEADERS[headerIndex]

    /**
     * Uno a la vez, porque cada uno puede tardar un segundo o más: la palanca un turno sí y uno no;
     * lo demás cambia despacio y se reparte el otro. null si por ahora no hay nada que pedir.
     */
    fun nextDid(): Int? {
        val lever = HondaLiveDecoder.LEVER_BRAKE.takeUnless(::isResting)
        val slow = SLOW_DIDS.filterNot(::isResting)
        val askLever = lever != null && (leverTurn || slow.isEmpty())
        leverTurn = !askLever
        return if (askLever) lever else slow.getOrNull(if (slow.isEmpty()) 0 else turn++ % slow.size)
    }

    /** Un dato que falla varias veces seguidas descansa un rato, pero nunca se abandona. */
    private fun isResting(did: Int): Boolean {
        val f = failures[did] ?: return false
        return f.value >= MAX_FAILURES && clock() - f.atMs < REST_MS
    }

    fun onResponse(did: Int, response: Elm327Response, stopped: Boolean) {
        val m = HondaLiveDecoder.message(response, did)
        if (m == null) {
            if (!headerConfirmed && ++headerFailures >= FAILURES_PER_HEADER) {
                headerFailures = 0
                headerIndex = (headerIndex + 1) % HEADERS.size
            }
            failures[did] = Reading((failures[did]?.value ?: 0) + 1, clock())
            return
        }
        failures -= did
        headerConfirmed = true
        val now = clock()
        when (did) {
            HondaLiveDecoder.LEVER_BRAKE -> {
                HondaLiveDecoder.lever(m)?.let { lever = Reading(it, now) }
                // En movimiento se lee muy espaciado: un freno de hace segundos engañaría.
                brake = if (stopped) HondaLiveDecoder.brakePressed(m)?.let { Reading(it, now) } else null
            }
            HondaLiveDecoder.AIR_CONDITIONING -> HondaLiveDecoder.acOn(m)?.let { acOn = Reading(it, now) }
            HondaLiveDecoder.AC_PRESSURE -> HondaLiveDecoder.acPressureKpa(m)?.let { acPressure = Reading(it, now) }
            HondaLiveDecoder.TRANSMISSION_TEMP -> HondaLiveDecoder.transmissionTempC(m)?.let { transmission = Reading(it, now) }
        }
    }

    /** Copia a [s] sólo lo que sigue vigente; lo vencido vuelve a N/D. */
    fun applyTo(s: VehicleSnapshot, stopped: Boolean): VehicleSnapshot = s.copy(
        gear = lever.fresh(LEVER_TTL_MS),
        brakePressed = if (stopped) brake.fresh(BRAKE_TTL_MS) else null,
        acOn = acOn.fresh(SLOW_TTL_MS),
        acPressureKpa = acPressure.fresh(SLOW_TTL_MS),
        transmissionTempC = transmission.fresh(SLOW_TTL_MS),
        agedReadings = buildMap {
            aged(HondaReading.GEAR, lever, LEVER_TTL_MS)
            aged(HondaReading.AC, acOn, SLOW_TTL_MS)
            aged(HondaReading.AC_PRESSURE, acPressure, SLOW_TTL_MS)
            aged(HondaReading.TRANSMISSION_TEMP, transmission, SLOW_TTL_MS)
        },
    )

    /** El reloj general del snapshot lo refrescan las RPM: la edad de estos datos se avisa aparte. */
    private fun MutableMap<HondaReading, Int>.aged(key: HondaReading, reading: Reading<*>?, ttlMs: Long) {
        val age = reading?.let { clock() - it.atMs } ?: return
        if (age in (VehicleSnapshot.DEFAULT_STALE_THRESHOLD_MS + 1)..ttlMs) put(key, (age / 1000).toInt())
    }

    private fun <T> Reading<T>?.fresh(ttlMs: Long): T? = this?.takeIf { clock() - it.atMs <= ttlMs }?.value

    companion object {
        const val MAX_FAILURES = 5
        const val REST_MS = 30_000L
        const val FAILURES_PER_HEADER = 3
        /** El primero es el que funcionó con este mismo escáner en la laptop. */
        val HEADERS = listOf("18DA0EF1", "DA0EF1")
        const val LEVER_TTL_MS = 15_000L
        const val BRAKE_TTL_MS = 5_000L
        const val SLOW_TTL_MS = 60_000L
        private val SLOW_DIDS = listOf(
            // El A/C va dos veces: su trama se pierde más que las otras.
            HondaLiveDecoder.TRANSMISSION_TEMP, HondaLiveDecoder.AIR_CONDITIONING,
            HondaLiveDecoder.AC_PRESSURE, HondaLiveDecoder.AIR_CONDITIONING,
        )
    }
}

/** Códigos guardados en el módulo de bolsas de aire (dirección 53). Sólo lectura. */
object HondaAirbag {
    /** Las dos formas de escribirlo; hay clones que sólo entienden una. */
    val HEADERS = listOf("18DA53F1", "DA53F1")
    const val RECEIVE_FILTER = "18DAF153"
    const val READ_CODES = "1902FF"

    data class Result(val status: ModuleReadStatus, val codes: List<DiagnosticTroubleCode>)

    /** 59 02 [máscara] y después 4 bytes por código: tres del DTC y uno de estado. */
    fun parse(response: Elm327Response): Result {
        val lines = (response as? Elm327Response.Data)?.lines
            ?: return Result(ModuleReadStatus.NO_RESPONSE, emptyList())
        val m = IsoTpFrames.assembleSparse(lines, sender = "53")
        if (m == null || m.byteAt(0) == 0x7F) return Result(ModuleReadStatus.NO_RESPONSE, emptyList())
        if (m.byteAt(0) != 0x59 || m.byteAt(1) != 0x02 || m.expected < 3) {
            return Result(ModuleReadStatus.NO_RESPONSE, emptyList())
        }
        val records = (m.expected - 3) / 4
        val codes = (0 until records).mapNotNull { r ->
            val b = (0 until 4).map { m.byteAt(3 + r * 4 + it) ?: return@mapNotNull null }
            val code = Elm327ResponseParser.decodeDtc(b[0], b[1]) ?: return@mapNotNull null
            val status = b[3]
            val confirmed = status and STATUS_CONFIRMED != 0
            val pending = status and STATUS_PENDING != 0
            val failingNow = status and STATUS_TEST_FAILED != 0
            // Sin ninguno de los tres bits el módulo sólo dice que conoce la prueba, no que falló.
            if (!confirmed && !pending && !failingNow) return@mapNotNull null
            DiagnosticTroubleCode(
                code = code,
                kind = if (confirmed) DtcKind.STORED else DtcKind.PENDING,
                module = DtcModule.AIRBAG,
                failureType = b[2].toString(16).uppercase().padStart(2, '0'),
                activeNow = failingNow,
            )
        }
        val wellFormed = m.complete && (m.expected - 3) % 4 == 0
        return Result(if (wellFormed) ModuleReadStatus.OK else ModuleReadStatus.INCOMPLETE, codes)
    }

    private const val STATUS_TEST_FAILED = 0x01
    private const val STATUS_PENDING = 0x04
    private const val STATUS_CONFIRMED = 0x08
}
