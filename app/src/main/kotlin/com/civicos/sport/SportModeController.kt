package com.civicos.sport

import android.content.Context
import android.net.Uri
import com.civicos.core.common.ApplicationScope
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.TurboSimulator
import com.civicos.data.VehicleRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class SportState(
    val output: TurboSimulator.Output = TurboSimulator.Output.IDLE,
    val maxBoostPsi: Double = 9.0,
    val peakBoostPsi: Double = 0.0,
    val blowOffCount: Int = 0,
    val source: DataSourceType = DataSourceType.NONE,
    val soundOn: Boolean = false,
    val customWhistle: Boolean = false,
    val customBlowOff: Boolean = false,
    val soundError: String? = null,
)

/**
 * Modo Deportivo: corre el turbo simulado a 30 Hz con las RPM y el acelerador
 * reales y alimenta el sintetizador. Vive en toda la app para que el sonido siga
 * aunque abras Maps o Waze. Sólo lee datos; no le manda nada al auto.
 */
@Singleton
class SportModeController @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
    private val vehicle: VehicleRepository,
) {
    private val engine = TurboSoundEngine()
    private val _state = MutableStateFlow(SportState())
    val state: StateFlow<SportState> = _state.asStateFlow()

    /** Pantallas que muestran el manómetro (aunque el sonido esté apagado). */
    private val viewers = MutableStateFlow(0)
    private var tickJob: Job? = null
    private var started = false
    private var loadedWhistle: String? = null
    private var loadedBlowOff: String? = null

    fun start() {
        if (started) return
        started = true
        scope.launch {
            combine(vehicle.preferences.map { it.sportSoundEnabled }.distinctUntilChanged(), viewers) { on, v -> on || v > 0 }
                .distinctUntilChanged()
                .collect { needed -> if (needed) startTicking() else stopTicking() }
        }
        scope.launch {
            vehicle.preferences.collect { p ->
                engine.setVolume(p.sportVolume)
                if (p.sportSoundEnabled) engine.start() else engine.stop()
                _state.update { it.copy(soundOn = p.sportSoundEnabled, maxBoostPsi = p.sportMaxBoostPsi) }
                if (p.sportWhistleUri != loadedWhistle) {
                    loadedWhistle = p.sportWhistleUri
                    engine.whistleSample = load(p.sportWhistleUri)
                    _state.update { it.copy(customWhistle = engine.whistleSample != null) }
                }
                if (p.sportBlowOffUri != loadedBlowOff) {
                    loadedBlowOff = p.sportBlowOffUri
                    engine.blowOffSample = load(p.sportBlowOffUri)
                    _state.update { it.copy(customBlowOff = engine.blowOffSample != null) }
                }
            }
        }
    }

    fun attachViewer() = viewers.update { it + 1 }
    fun detachViewer() = viewers.update { (it - 1).coerceAtLeast(0) }

    /** Botón "Probar": un blow-off para ajustar el volumen con el auto parado. */
    fun testBlowOff() {
        engine.start()
        engine.triggerBlowOff()
        if (!_state.value.soundOn) {
            scope.launch {
                delay(3_000)
                if (!vehicle.preferences.value.sportSoundEnabled) engine.stop()
            }
        }
    }

    fun resetPeak() = _state.update { it.copy(peakBoostPsi = 0.0, blowOffCount = 0) }

    private suspend fun load(uri: String?): TurboSoundEngine.Sample? {
        if (uri == null) return null
        val sample = withContext(Dispatchers.IO) { SoundDecoder.decode(context, Uri.parse(uri)) }
        _state.update { it.copy(soundError = if (sample == null) "No se pudo leer el sonido elegido; se usa el de Civic OS." else null) }
        return sample
    }

    private fun startTicking() {
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            var sim = TurboSimulator(TurboSimulator.Config(maxBoostPsi = _state.value.maxBoostPsi))
            var simBoost = _state.value.maxBoostPsi
            while (isActive) {
                val max = _state.value.maxBoostPsi
                if (max != simBoost) {
                    sim = TurboSimulator(TurboSimulator.Config(maxBoostPsi = max))
                    simBoost = max
                }
                val s = vehicle.snapshot.value
                val now = System.currentTimeMillis()
                val out = sim.update(s.rpm, s.throttlePercent, now, if (s.timestampMs == 0L) now else s.timestampMs)
                engine.setSpool(out.spool)
                if (out.blowOff && _state.value.soundOn) engine.triggerBlowOff()
                _state.update {
                    it.copy(
                        output = out,
                        source = s.source,
                        peakBoostPsi = maxOf(it.peakBoostPsi, out.boostPsi),
                        blowOffCount = it.blowOffCount + if (out.blowOff) 1 else 0,
                    )
                }
                delay(33)
            }
        }
    }

    private fun stopTicking() {
        tickJob?.cancel()
        tickJob = null
        engine.setSpool(0.0)
        _state.update { it.copy(output = TurboSimulator.Output.IDLE) }
    }
}
