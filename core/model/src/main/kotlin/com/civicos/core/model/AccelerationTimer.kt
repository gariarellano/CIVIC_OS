package com.civicos.core.model

/**
 * Cronómetro de aceleración (0 a 100 km/h o 0 a 60 mph) basado en la
 * velocidad que reporta la ECU. La precisión depende de la frecuencia de
 * muestreo del adaptador (típicamente ±0.3 s con un ELM327).
 */
class AccelerationTimer(val targetKmh: Double = 100.0, private val timeoutMs: Long = 60_000L) {

    sealed interface State {
        /** Esperando a que el vehículo se detenga por completo. */
        data object WaitingForStop : State
        /** Detenido: el cronómetro arranca al empezar a moverse. */
        data object Ready : State
        data class Running(val startMs: Long, val elapsedMs: Long, val speedKmh: Double) : State
        data class Finished(val elapsedMs: Long, val uncertaintyMs: Long) : State
        data class Aborted(val reason: String) : State
    }

    var state: State = State.WaitingForStop
        private set

    private var lastStopMs = 0L
    private var startMs = 0L
    private var prevMs = 0L
    private var prevSpeed = 0.0
    private var peakSpeed = 0.0
    private var maxStepMs = 0L

    fun reset() {
        state = State.WaitingForStop
    }

    fun update(speedKmh: Double?, timestampMs: Long): State {
        if (speedKmh == null) {
            if (state is State.Running) state = State.Aborted("Se perdió la lectura de velocidad")
            return state
        }
        when (val st = state) {
            State.WaitingForStop -> if (speedKmh < 0.5) {
                state = State.Ready
                lastStopMs = timestampMs
            }
            // El resultado se conserva hasta que el usuario reinicie el cronómetro.
            is State.Finished, is State.Aborted -> Unit
            State.Ready -> {
                if (speedKmh < 0.5) {
                    lastStopMs = timestampMs
                } else {
                    // El arranque ocurrió entre la última muestra en 0 y ésta: se toma el punto medio.
                    startMs = (lastStopMs + timestampMs) / 2
                    maxStepMs = timestampMs - lastStopMs
                    prevMs = timestampMs
                    prevSpeed = speedKmh
                    peakSpeed = speedKmh
                    state = if (speedKmh >= targetKmh) State.Aborted("Muestreo insuficiente para medir")
                    else State.Running(startMs, timestampMs - startMs, speedKmh)
                }
            }
            is State.Running -> {
                if (timestampMs <= prevMs) return state
                maxStepMs = maxOf(maxStepMs, timestampMs - prevMs)
                when {
                    speedKmh >= targetKmh -> {
                        // Interpolación lineal del cruce del objetivo.
                        val fraction = ((targetKmh - prevSpeed) / (speedKmh - prevSpeed)).coerceIn(0.0, 1.0)
                        val crossMs = prevMs + ((timestampMs - prevMs) * fraction).toLong()
                        state = State.Finished(crossMs - startMs, maxStepMs / 2)
                    }
                    speedKmh < peakSpeed - 5.0 -> state = State.Aborted("La velocidad bajó durante la medición")
                    timestampMs - startMs > timeoutMs -> state = State.Aborted("Tardó más de ${timeoutMs / 1000} s")
                    else -> state = State.Running(startMs, timestampMs - startMs, speedKmh)
                }
                prevMs = timestampMs
                prevSpeed = speedKmh
                peakSpeed = maxOf(peakSpeed, speedKmh)
            }
        }
        return state
    }

    companion object {
        const val SIXTY_MPH_IN_KMH = 96.56064
    }
}
