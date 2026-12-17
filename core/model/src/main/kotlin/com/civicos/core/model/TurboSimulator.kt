package com.civicos.core.model

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Turbo de mentira para el "Modo Deportivo". El R18Z1 es atmosférico: aquí sólo
 * se calcula una presión de turbo *simulada* a partir de las RPM y del acelerador
 * reales, para mover el manómetro y los sonidos. No escribe nada al auto.
 *
 * - Las RPM del OBD2 llegan a saltos (4–10 por segundo), así que se suavizan.
 * - El acelerador absoluto (PID 0111) no va de 0 a 100: en muchos autos marca
 *   ~12–18 % cerrado y ~75–85 % a fondo. Se aprende el mínimo y el máximo vistos.
 * - El "blow-off" se dispara al soltar el acelerador de golpe con presión arriba.
 */
class TurboSimulator(private val config: Config = Config()) {

    data class Config(
        /** Presión máxima simulada, en psi. */
        val maxBoostPsi: Double = 9.0,
        /** Vacío que se muestra con el acelerador cerrado, en psi (negativo). */
        val idleVacuumPsi: Double = -9.0,
        /** RPM donde el turbo empieza a cargar y donde da toda la presión. */
        val spoolStartRpm: Double = 1_800.0,
        val fullBoostRpm: Double = 3_800.0,
        /** Constantes de tiempo (s): subir presión (turbo lag) y bajarla. */
        val spoolUpSeconds: Double = 0.55,
        val spoolDownSeconds: Double = 0.30,
        /** Suavizado de RPM y acelerador (s). */
        val inputSmoothingSeconds: Double = 0.12,
        /** Blow-off: presión mínima, caída mínima del pedal (0..1) y ventana de tiempo. */
        val blowOffMinBoostPsi: Double = 3.0,
        val blowOffMinPedalDrop: Double = 0.35,
        val blowOffWindowMs: Long = 450L,
        val blowOffCooldownMs: Long = 900L,
        /** Si no llegan datos nuevos en este tiempo, el turbo se apaga solo. */
        val staleAfterMs: Long = 1_500L,
    )

    data class Output(
        /** Presión simulada en psi (negativa = vacío). */
        val boostPsi: Double,
        /** 0..1: qué tan cargado está el turbo (para el silbido). */
        val spool: Double,
        /** 0..1: pedal normalizado con el mínimo y máximo aprendidos. */
        val pedal: Double,
        val smoothedRpm: Double,
        /** true sólo en la actualización en que se dispara el blow-off. */
        val blowOff: Boolean,
        /** false si no hay RPM, el motor está apagado o los datos se quedaron viejos. */
        val active: Boolean,
    ) {
        companion object {
            val IDLE = Output(0.0, 0.0, 0.0, 0.0, blowOff = false, active = false)
        }
    }

    private var lastUpdateMs = 0L
    private var lastDataMs = 0L
    private var rpm = 0.0
    private var pedal = 0.0
    private var boost = 0.0
    private var throttleMin: Double? = null
    private var throttleMax: Double? = null
    private var lastBlowOffMs = Long.MIN_VALUE / 2
    /** Historial corto del pedal para detectar la soltada (tiempo, pedal). */
    private val pedalHistory = ArrayDeque<Pair<Long, Double>>()

    var output: Output = Output.IDLE
        private set

    /**
     * Avanza la simulación. Se puede llamar más seguido que lo que llegan datos
     * (p. ej. 30 veces por segundo) para que la aguja y el sonido se muevan suave.
     * [dataTimestampMs] es cuándo llegó el último dato real del escáner.
     */
    fun update(rawRpm: Double?, rawThrottlePercent: Double?, nowMs: Long, dataTimestampMs: Long = nowMs): Output {
        val dt = if (lastUpdateMs == 0L) 0.0 else ((nowMs - lastUpdateMs).coerceIn(0L, 500L)) / 1000.0
        lastUpdateMs = nowMs
        lastDataMs = dataTimestampMs
        val stale = nowMs - lastDataMs > config.staleAfterMs
        val engineOn = rawRpm != null && rawRpm > 300.0 && !stale

        val targetRpm = if (engineOn) rawRpm!! else 0.0
        val targetPedal = if (engineOn) normalizePedal(rawThrottlePercent) else 0.0
        val a = smoothing(dt, config.inputSmoothingSeconds)
        rpm += (targetRpm - rpm) * a
        pedal += (targetPedal - pedal) * a
        if (dt == 0.0) { rpm = targetRpm; pedal = targetPedal }

        // Presión objetivo: el pedal pide, las RPM permiten.
        val rpmFactor = smoothStep(config.spoolStartRpm, config.fullBoostRpm, rpm)
        val pedalFactor = smoothStep(0.15, 0.85, pedal)
        val target = if (!engineOn) {
            0.0
        } else {
            val positive = config.maxBoostPsi * rpmFactor * pedalFactor
            // Con el pedal casi suelto se muestra vacío, como un manómetro real.
            val vacuum = config.idleVacuumPsi * (1.0 - smoothStep(0.0, 0.35, pedal))
            positive + vacuum
        }

        // Blow-off: pedal cae fuerte en poco tiempo con presión arriba.
        pedalHistory.addLast(nowMs to pedal)
        while (pedalHistory.isNotEmpty() && nowMs - pedalHistory.first().first > config.blowOffWindowMs) pedalHistory.removeFirst()
        val recentMax = pedalHistory.maxOfOrNull { it.second } ?: pedal
        var blowOff = false
        if (engineOn &&
            boost >= config.blowOffMinBoostPsi &&
            recentMax - pedal >= config.blowOffMinPedalDrop &&
            nowMs - lastBlowOffMs >= config.blowOffCooldownMs
        ) {
            blowOff = true
            lastBlowOffMs = nowMs
            pedalHistory.clear()
        }

        val tau = when {
            blowOff -> 0.0
            target > boost -> config.spoolUpSeconds
            else -> config.spoolDownSeconds
        }
        if (blowOff) {
            // La válvula descarga: la presión se va casi de inmediato.
            boost = min(boost, 0.0)
        }
        boost += (target - boost) * if (dt == 0.0) 0.0 else smoothing(dt, tau)
        if (!engineOn && dt == 0.0) boost = 0.0

        val spool = if (engineOn) (max(0.0, boost) / config.maxBoostPsi).coerceIn(0.0, 1.0) else 0.0
        output = Output(boost, spool, pedal, rpm, blowOff, engineOn)
        return output
    }

    private fun normalizePedal(raw: Double?): Double {
        if (raw == null) return 0.0
        val lo = min(throttleMin ?: raw, raw).coerceAtMost(30.0)
        val hi = max(throttleMax ?: raw, raw)
        throttleMin = lo
        throttleMax = hi
        // Hasta que se vea el pedal a fondo, se supone un rango típico de 55 puntos.
        val span = max(hi - lo, 55.0)
        return ((raw - lo) / span).coerceIn(0.0, 1.0)
    }

    private fun smoothing(dt: Double, tau: Double): Double =
        if (tau <= 0.0) 1.0 else 1.0 - exp(-dt / tau)

    private fun smoothStep(edge0: Double, edge1: Double, x: Double): Double {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }
}
