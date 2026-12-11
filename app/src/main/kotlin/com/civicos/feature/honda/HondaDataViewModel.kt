package com.civicos.feature.honda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.data.VehicleRepository
import com.civicos.vehicle.obd.EcuTarget
import com.civicos.vehicle.obd.EnhancedPid
import com.civicos.vehicle.obd.EnhancedReadResult
import com.civicos.vehicle.obd.HondaEnhancedCatalog
import com.civicos.vehicle.obd.LeverPosition
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProbeResult(val result: EnhancedReadResult, val atMs: Long)

data class ScanHit(val did: Int, val result: EnhancedReadResult)

data class HondaDataUiState(
    val target: EcuTarget = EcuTarget.PCM,
    val results: Map<String, ProbeResult> = emptyMap(),
    val liveIds: Set<String> = emptySet(),
    val scanPrefix: Int = 0x22,
    val scanning: Boolean = false,
    /** Identificadores consultados en el escaneo actual (0..256). */
    val scanProgress: Int = 0,
    val scanHits: List<ScanHit> = emptyList(),
    val scanRejected: Int = 0,
    val scanSilent: Int = 0,
    val scanMessage: String? = null,
    /** Prueba de la palanca: lectura cada segundo de los identificadores que respondieron. */
    val leverWatching: Boolean = false,
    val leverLatest: Map<Int, EnhancedReadResult> = emptyMap(),
    val leverSamples: Map<LeverPosition, Map<Int, IntArray>> = emptyMap(),
) {
    /** Identificadores a vigilar: los que respondieron en el escaneo, o los que ya respondió este Civic. */
    val leverDids: List<Int>
        get() = scanHits.filter { it.result is EnhancedReadResult.Value }.map { it.did }.ifEmpty { KNOWN_RESPONDING_DIDS }

    companion object {
        /** Respondieron en el Civic LX 2013 del usuario (escaneo 22 22xx por 7DF). */
        val KNOWN_RESPONDING_DIDS = listOf(0x2241, 0x2242)
    }
}

/**
 * Explorador de datos propios de Honda. Sólo usa el servicio 0x22 (lectura)
 * y sólo con el adaptador real: con el simulador no se inventan valores.
 */
@HiltViewModel
class HondaDataViewModel @Inject constructor(private val repository: VehicleRepository) : ViewModel() {
    private val _state = MutableStateFlow(HondaDataUiState())
    val state: StateFlow<HondaDataUiState> = _state.asStateFlow()

    val candidates: List<EnhancedPid> = HondaEnhancedCatalog.candidates

    private val liveJobs = mutableMapOf<String, Job>()
    private var scanJob: Job? = null

    fun setTarget(target: EcuTarget) = _state.update { it.copy(target = target, results = emptyMap()) }

    fun read(pid: EnhancedPid) {
        viewModelScope.launch { readOnce(pid) }
    }

    private suspend fun readOnce(pid: EnhancedPid): EnhancedReadResult {
        val source = repository.obdSource.value
        val result = source?.readEnhanced(_state.value.target, pid.did)
            ?: EnhancedReadResult.Failure("Disponible sólo con el adaptador OBD2 real")
        _state.update { it.copy(results = it.results + (pid.id to ProbeResult(result, System.currentTimeMillis()))) }
        return result
    }

    fun setLive(pid: EnhancedPid, on: Boolean) {
        liveJobs.remove(pid.id)?.cancel()
        _state.update { it.copy(liveIds = if (on) it.liveIds + pid.id else it.liveIds - pid.id) }
        if (!on) return
        liveJobs[pid.id] = viewModelScope.launch {
            while (isActive) {
                val result = readOnce(pid)
                // Si la ECU no tiene el dato, no tiene caso seguir preguntando.
                if (result !is EnhancedReadResult.Value) {
                    _state.update { it.copy(liveIds = it.liveIds - pid.id) }
                    return@launch
                }
                delay(LIVE_INTERVAL_MS)
            }
        }
    }

    fun changePrefix(delta: Int) {
        if (_state.value.scanning) return
        _state.update { it.copy(scanPrefix = (it.scanPrefix + delta).mod(0x100)) }
    }

    fun startScan() {
        if (scanJob?.isActive == true) return
        val prefix = _state.value.scanPrefix
        val target = _state.value.target
        _state.update {
            it.copy(scanning = true, scanProgress = 0, scanHits = emptyList(), scanRejected = 0, scanSilent = 0, scanMessage = null)
        }
        scanJob = viewModelScope.launch {
            try {
                for (lo in 0..0xFF) {
                    val source = repository.obdSource.value
                    if (source == null) {
                        _state.update { it.copy(scanMessage = "Disponible sólo con el adaptador OBD2 real") }
                        break
                    }
                    val did = (prefix shl 8) or lo
                    val result = source.readEnhanced(target, did)
                    if (result is EnhancedReadResult.Failure && result.message.startsWith("Sin conexión")) {
                        _state.update { it.copy(scanMessage = result.message) }
                        break
                    }
                    _state.update { s ->
                        when (result) {
                            is EnhancedReadResult.Value -> s.copy(scanHits = s.scanHits + ScanHit(did, result))
                            is EnhancedReadResult.Negative ->
                                // "Acceso restringido" o "condiciones no correctas" indican que el dato existe.
                                if (result.code == 0x31 || result.code == 0x11) s.copy(scanRejected = s.scanRejected + 1)
                                else s.copy(scanHits = s.scanHits + ScanHit(did, result))
                            else -> s.copy(scanSilent = s.scanSilent + 1)
                        }.copy(scanProgress = lo + 1)
                    }
                }
            } finally {
                _state.update { it.copy(scanning = false) }
            }
        }
    }

    private var leverJob: Job? = null

    fun setLeverWatching(on: Boolean) {
        leverJob?.cancel()
        leverJob = null
        _state.update { it.copy(leverWatching = on) }
        if (!on) return
        leverJob = viewModelScope.launch {
            while (isActive) {
                val source = repository.obdSource.value
                if (source == null) {
                    _state.update { it.copy(leverWatching = false, scanMessage = "Disponible sólo con el adaptador OBD2 real") }
                    return@launch
                }
                val target = _state.value.target
                for (did in _state.value.leverDids) {
                    val result = source.readEnhanced(target, did)
                    _state.update { it.copy(leverLatest = it.leverLatest + (did to result)) }
                }
                delay(LEVER_INTERVAL_MS)
            }
        }
    }

    /** Guarda lo último que respondió el auto como la posición [position] de la palanca. */
    fun captureLever(position: LeverPosition) = _state.update { s ->
        val values = s.leverLatest.mapNotNull { (did, r) -> (r as? EnhancedReadResult.Value)?.let { did to it.data } }.toMap()
        if (values.isEmpty()) s else s.copy(leverSamples = s.leverSamples + (position to values))
    }

    fun clearLever() = _state.update { it.copy(leverSamples = emptyMap()) }

    fun cancelScan() {
        scanJob?.cancel()
        _state.update { it.copy(scanning = false, scanMessage = "Escaneo detenido") }
    }

    override fun onCleared() {
        liveJobs.values.forEach { it.cancel() }
        scanJob?.cancel()
        leverJob?.cancel()
    }

    companion object {
        private const val LIVE_INTERVAL_MS = 2_000L
        private const val LEVER_INTERVAL_MS = 1_000L
    }
}
