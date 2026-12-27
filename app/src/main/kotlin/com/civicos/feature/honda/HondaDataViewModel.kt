package com.civicos.feature.honda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.data.VehicleRepository
import com.civicos.vehicle.obd.BenchmarkResult
import com.civicos.vehicle.obd.BitSignal
import com.civicos.vehicle.obd.EcuRoute
import com.civicos.vehicle.obd.EcuTarget
import com.civicos.vehicle.obd.EnhancedPid
import com.civicos.vehicle.obd.EnhancedReadResult
import com.civicos.vehicle.obd.HondaDid
import com.civicos.vehicle.obd.HondaEnhancedCatalog
import com.civicos.vehicle.obd.HondaSignalCatalog
import com.civicos.vehicle.obd.LeverPosition
import com.civicos.vehicle.obd.ObdTransportException
import com.civicos.vehicle.obd.SaePidNames
import com.civicos.vehicle.obd.ScannerReport
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ProbeResult(val result: EnhancedReadResult, val atMs: Long)

/** Resultado de consultar un identificador Honda del catálogo por sus rutas. */
data class DidProbe(
    /** Ruta que respondió con datos (null si ninguna). */
    val route: EcuRoute?,
    val result: EnhancedReadResult,
    val attempts: List<Pair<EcuRoute, EnhancedReadResult>>,
    val atMs: Long,
    /** Líneas crudas del escáner por ruta, tal como llegaron. */
    val rawLines: Map<EcuRoute, List<String>> = emptyMap(),
)

data class AdapterInfo(
    val version: String?,
    val protocol: String?,
    val supportedPids: List<Int>,
)

enum class LabSection(val label: String) {
    SIGNALS("Señales Honda"),
    PIDS("PIDs de tu auto"),
    ADAPTER("Adaptador"),
    TOOLS("Herramientas"),
}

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
    val section: LabSection = LabSection.SIGNALS,
    val labResults: Map<Int, DidProbe> = emptyMap(),
    /** Identificador que se está consultando ahora (null si nada). */
    val labBusyDid: Int? = null,
    val labRunningAll: Boolean = false,
    val adapter: AdapterInfo? = null,
    val benchmarkProgress: Float? = null,
    val benchmark: BenchmarkResult? = null,
    val benchmarkMessage: String? = null,
    val scannerProgress: Float? = null,
    val scannerReport: ScannerReport? = null,
    val scannerMessage: String? = null,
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

    val catalog: List<HondaDid> = HondaSignalCatalog.all

    /** Ruta del motor que ya respondió; se prueba primero en las siguientes consultas. */
    private var preferredPcmRoute: EcuRoute? = null
    private var labJob: Job? = null
    private var benchmarkJob: Job? = null

    fun setSection(section: LabSection) {
        _state.update { it.copy(section = section) }
        if (section == LabSection.PIDS || section == LabSection.ADAPTER) refreshAdapterInfo()
    }

    fun refreshAdapterInfo() {
        val source = repository.obdSource.value
        _state.update {
            it.copy(
                adapter = source?.let { s ->
                    AdapterInfo(s.adapterVersion, s.protocol?.label, s.supportedPids.value.sorted())
                },
            )
        }
    }

    private fun orderedRoutes(did: HondaDid): List<EcuRoute> {
        val preferred = preferredPcmRoute
        // En un auto de 29 bits la ruta 7E0 (11 bits) no existe: ni se intenta.
        val routes = if (repository.obdSource.value?.is29BitBus == true) did.routes - EcuRoute.PCM_11 else did.routes
        if (routes.isEmpty()) return did.routes.take(1)
        return if (preferred != null && preferred in routes) listOf(preferred) + (routes - preferred) else routes
    }

    private suspend fun probe(did: HondaDid): DidProbe {
        val attempts = mutableListOf<Pair<EcuRoute, EnhancedReadResult>>()
        val raw = mutableMapOf<EcuRoute, List<String>>()
        _state.update { it.copy(labBusyDid = did.did) }
        for (route in orderedRoutes(did)) {
            val source = repository.obdSource.value
            var result = source?.let { safely { it.readOnRoute(route, did.did) } }
                ?: EnhancedReadResult.Failure("Disponible sólo con el adaptador OBD2 real")
            source?.lastRawLines?.let { raw[route] = it }
            // Si faltó una parte con algún dato, se repite y se queda la lectura que traiga más.
            var tries = 1
            while (source != null && result is EnhancedReadResult.Incomplete && tries < LAB_TRIES && did.arrived(result) < did.signals.size) {
                tries++
                delay(LAB_PAUSE_MS)
                val again = safely { source.readOnRoute(route, did.did) }
                if (again is EnhancedReadResult.Value || did.arrived(again) > did.arrived(result)) {
                    result = again
                    raw[route] = source.lastRawLines
                }
            }
            attempts += route to result
            if (result is EnhancedReadResult.Value) {
                if (route == EcuRoute.PCM_11 || route == EcuRoute.PCM_29) preferredPcmRoute = route
                break
            }
            if (result is EnhancedReadResult.Failure && source == null) break
            delay(LAB_PAUSE_MS)
        }
        val best = attempts.firstOrNull { it.second is EnhancedReadResult.Value }
            ?: attempts.firstOrNull { it.second is EnhancedReadResult.Incomplete }
            ?: attempts.firstOrNull { it.second is EnhancedReadResult.Negative }
            ?: attempts.last()
        val probe = DidProbe(best.first.takeIf { best.second is EnhancedReadResult.Value }, best.second, attempts, System.currentTimeMillis(), raw)
        _state.update { it.copy(labResults = it.labResults + (did.did to probe), labBusyDid = null) }
        return probe
    }

    fun probeDid(did: HondaDid) {
        if (labJob?.isActive == true) return
        labJob = viewModelScope.launch { probe(did) }
    }

    /** Consulta todo el catálogo, uno por uno y con pausas, en el orden recomendado. */
    fun probeAll() {
        if (labJob?.isActive == true) return
        labJob = viewModelScope.launch {
            _state.update { it.copy(labRunningAll = true) }
            try {
                for (did in catalog) {
                    probe(did)
                    delay(LAB_PAUSE_MS)
                }
            } finally {
                _state.update { it.copy(labRunningAll = false, labBusyDid = null) }
            }
        }
    }

    fun stopLab() {
        labJob?.cancel()
        _state.update { it.copy(labRunningAll = false, labBusyDid = null) }
    }

    /** Prueba de velocidad: RPM y velocidad seguidas durante 20 s, con el sondeo normal en pausa. */
    fun runBenchmark() {
        if (benchmarkJob?.isActive == true) return
        benchmarkJob = viewModelScope.launch {
            val source = repository.obdSource.value
            if (source == null) {
                _state.update { it.copy(benchmarkMessage = "Disponible sólo con el adaptador OBD2 real") }
                return@launch
            }
            _state.update { it.copy(benchmarkProgress = 0f, benchmarkMessage = null) }
            try {
                val result = try {
                    source.benchmark(listOf("010C", "010D"), BENCHMARK_MS) { p -> _state.update { it.copy(benchmarkProgress = p) } }
                } catch (e: ObdTransportException) {
                    null
                }
                _state.update {
                    it.copy(benchmark = result, benchmarkMessage = if (result == null) "Sin conexión con el adaptador" else null)
                }
            } finally {
                _state.update { it.copy(benchmarkProgress = null) }
            }
        }
    }

    /** Compara las formas de leer que aguanta el escáner (unos 45 s, con el sondeo normal en pausa). */
    fun measureScanner() {
        if (benchmarkJob?.isActive == true) return
        benchmarkJob = viewModelScope.launch {
            val source = repository.obdSource.value
            _state.update { it.copy(scannerProgress = 0f, scannerMessage = null) }
            try {
                val report = source?.measureScanner { p -> _state.update { it.copy(scannerProgress = p) } }
                _state.update { it.copy(scannerReport = report ?: it.scannerReport, scannerMessage = if (report == null) "Sin conexión con el escáner" else null) }
            } finally {
                _state.update { it.copy(scannerProgress = null) }
            }
        }
    }

    fun stopMeasuring() {
        benchmarkJob?.cancel()
        _state.update { it.copy(scannerProgress = null, scannerMessage = "Medición detenida") }
    }

    fun stopBenchmark() {
        benchmarkJob?.cancel()
        _state.update { it.copy(benchmarkProgress = null, benchmarkMessage = "Prueba detenida") }
    }

    /** Texto con todo lo encontrado, para copiarlo y compartirlo. */
    fun buildReport(): String = buildString {
        val s = _state.value
        appendLine("CIVIC OS · Laboratorio Honda · ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(java.util.Date())}")
        s.adapter?.let { a ->
            appendLine("Adaptador: ${a.version ?: "N/D"} · Protocolo: ${a.protocol ?: "N/D"}")
            appendLine("PIDs 01 soportados (${a.supportedPids.size}): " + a.supportedPids.joinToString(" ") { SaePidNames.hex(it) })
        }
        s.benchmark?.let { b ->
            appendLine(
                "Velocidad: ${"%.1f".format(b.validPerSecond)} resp/s · p50 ${b.latencyP50Ms ?: "-"} ms · p95 ${b.latencyP95Ms ?: "-"} ms · " +
                    "errores ${b.errors} · sin datos ${b.noData} · tiempo agotado ${b.timeouts} de ${b.requests}",
            )
        }
        s.scannerReport?.let { r ->
            appendLine("Medición del escáner:")
            r.standard.forEach { appendLine("  Comunes, ${it.mode.label}: ${"%.1f".format(it.valuesPerSecond)} por s, ${it.valid} de ${it.asked}") }
            r.blocks.forEach { b ->
                appendLine(
                    "  22 ${b.did.toString(16).uppercase()}, ${b.mode.label}: " +
                        if (b.accepted) "${b.averageMs?.toInt() ?: "-"} ms, ${"%.1f".format(b.frames ?: 0.0)} de 9 partes, dato ${b.useful} de ${b.reads}" else "no lo acepta",
                )
            }
        }
        for (did in catalog) {
            val p = s.labResults[did.did] ?: continue
            appendLine("22 ${did.hexId} [${did.title}]")
            p.attempts.forEach { (route, r) ->
                appendLine("  ${route.shortLabel}: ${describeResult(r)}")
                p.rawLines[route]?.let { lines -> appendLine("    crudo: " + lines.joinToString(" | ")) }
            }
            did.signals.forEach { sig ->
                appendLine("  ${sig.label}: ${sig.valueIn(p.result)?.let { "%.${sig.decimals}f".format(it) } ?: "N/D"} ${sig.unit}")
            }
        }
    }

    fun setTarget(target: EcuTarget) = _state.update { it.copy(target = target, results = emptyMap()) }

    fun read(pid: EnhancedPid) {
        viewModelScope.launch { readOnce(pid) }
    }

    private suspend fun readOnce(pid: EnhancedPid): EnhancedReadResult {
        val source = repository.obdSource.value
        val result = source?.let { safely { it.readEnhanced(_state.value.target, pid.did) } }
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
                    val result = safely { source.readEnhanced(target, did) }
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
                    val result = safely { source.readEnhanced(target, did) }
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
        labJob?.cancel()
        benchmarkJob?.cancel()
    }

    companion object {
        private const val LIVE_INTERVAL_MS = 2_000L
        private const val LEVER_INTERVAL_MS = 1_000L
        private const val LAB_PAUSE_MS = 300L
        private const val LAB_TRIES = 3
        private const val BENCHMARK_MS = 20_000L
    }
}

/** Valor de la señal en esta respuesta, o null si no llegó la parte que lo trae. */
fun BitSignal.valueIn(result: EnhancedReadResult?): Double? = when (result) {
    is EnhancedReadResult.Value -> decode(result.data)
    is EnhancedReadResult.Incomplete -> result.partial?.let { decode(it) }
    else -> null
}

/** Cuántas señales del identificador llegaron en esta respuesta. */
fun HondaDid.arrived(result: EnhancedReadResult?): Int = signals.count { it.valueIn(result) != null }

/** Una respuesta a la que le faltan partes, dicha según si llegó lo que se buscaba. */
fun HondaDid.describePartial(result: EnhancedReadResult.Incomplete): String {
    val arrived = arrived(result)
    return when {
        signals.isEmpty() -> "Llegó una parte: ${result.received} de ${result.expected} bytes"
        arrived == signals.size -> "Llegó lo que se necesita (el resto del bloque no hace falta)"
        arrived > 0 -> "Llegaron $arrived de ${signals.size} datos; repite para buscar los demás"
        else -> "El auto contestó, pero tu escáner perdió la parte con este dato"
    }
}

/** Si el escáner se desconecta a media consulta es una lectura fallida, no una falla de la app. */
private suspend fun safely(read: suspend () -> EnhancedReadResult): EnhancedReadResult = try {
    read()
} catch (e: ObdTransportException) {
    EnhancedReadResult.Failure("Sin conexión con el escáner")
}

fun describeResult(result: EnhancedReadResult?): String = when (result) {
    null -> "Sin consultar"
    is EnhancedReadResult.Value -> "Responde: ${result.hex}"
    is EnhancedReadResult.Incomplete -> "Llegó una parte: ${result.received} de ${result.expected} bytes"
    is EnhancedReadResult.Negative -> result.description
    EnhancedReadResult.NoResponse -> "Sin respuesta"
    is EnhancedReadResult.Failure -> result.message
}
