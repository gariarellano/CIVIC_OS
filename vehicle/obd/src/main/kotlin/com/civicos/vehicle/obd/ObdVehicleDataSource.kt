package com.civicos.vehicle.obd

import com.civicos.core.model.ClearCodesConfirmation
import com.civicos.core.model.ClearCodesResult
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.FreezeFrame
import com.civicos.core.model.FreezeFrameField
import com.civicos.core.model.FreezeFrameResult
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DtcKind
import com.civicos.core.model.DtcReadResult
import com.civicos.core.model.ModuleReadStatus
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.VehicleDataSource
import com.civicos.core.model.VehicleSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ObdPollingConfig(
    /** Intervalo para RPM, velocidad, acelerador y carga. */
    val fastIntervalMs: Long = 250L,
    /** Cada cuántos ciclos rápidos se consultan los PIDs lentos (temperaturas, combustible...). */
    val slowEveryNCycles: Int = 8,
    /**
     * Descanso entre datos Honda (palanca, freno, A/C, transmisión), en veces lo que tardó el último:
     * así un escáner lento no deja sin turno a las RPM y la velocidad. En movimiento pesan más.
     */
    val hondaRestStopped: Int = 1,
    val hondaRestMoving: Int = 2,
    val hondaMinRestMs: Long = 500L,
    /** Cada cuántos ciclos se lee el contador de km (cambia de km en km, no urge). */
    val distanceEveryNCycles: Int = 80,
    val autoReconnect: Boolean = true,
    val maxConsecutiveFailures: Int = 3,
    val maxReconnectDelayMs: Long = 30_000L,
)

/** Última respuesta a una consulta Honda, tal como llegó. */
data class HondaExchange(val header: String, val durationMs: Long, val understood: Boolean, val raw: List<String>)

data class HondaLinkStatus(
    val asked: Int = 0,
    val answered: Int = 0,
    val last: Map<String, HondaExchange> = emptyMap(),
    /** Veces que se perdió la conexión desde que se abrió la app, y por qué la última. */
    val drops: Int = 0,
    val lastDrop: String? = null,
)

/**
 * Fuente de datos real basada en un ELM327. Sólo consulta los PIDs que el
 * vehículo declaró soportar; lo demás queda como N/D.
 */
class ObdVehicleDataSource(
    private val transportFactory: () -> ObdTransport,
    private val scope: CoroutineScope,
    private val config: ObdPollingConfig = ObdPollingConfig(),
    val log: ObdCommunicationLog = ObdCommunicationLog(),
    private val clock: () -> Long = System::currentTimeMillis,
) : VehicleDataSource {

    override val type: DataSourceType = DataSourceType.OBD_BLUETOOTH

    private val _snapshot = MutableStateFlow(VehicleSnapshot.EMPTY)
    override val snapshot: StateFlow<VehicleSnapshot> = _snapshot.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _supportedPids = MutableStateFlow<Set<Int>>(emptySet())
    val supportedPids: StateFlow<Set<Int>> = _supportedPids.asStateFlow()

    private val _hondaLink = MutableStateFlow(HondaLinkStatus())
    /** Cómo han contestado los datos Honda, para el Modo técnico. */
    val hondaLink: StateFlow<HondaLinkStatus> = _hondaLink.asStateFlow()

    /** Pausa el sondeo normal (prueba de velocidad del adaptador). */
    @Volatile var pollingPaused: Boolean = false

    /** Versión que reporta el adaptador al reiniciarlo (ATZ). */
    val adapterVersion: String? get() = connection?.adapterVersion
    /** Protocolo detectado con el vehículo. */
    val protocol: Elm327Protocol? get() = connection?.protocol

    private var job: Job? = null
    @Volatile private var connection: Elm327Connection? = null

    val fastPids = listOf(
        StandardPid.ENGINE_RPM, StandardPid.VEHICLE_SPEED,
        StandardPid.THROTTLE_POSITION, StandardPid.ENGINE_LOAD,
        // El MAF va en el ciclo rápido para que el consumo instantáneo siga a la velocidad.
        StandardPid.MAF_AIR_FLOW,
    )
    val slowPids = listOf(
        StandardPid.COOLANT_TEMP, StandardPid.INTAKE_AIR_TEMP, StandardPid.INTAKE_MANIFOLD_PRESSURE,
        StandardPid.FUEL_LEVEL, StandardPid.CONTROL_MODULE_VOLTAGE,
        StandardPid.ENGINE_OIL_TEMP, StandardPid.SHORT_TERM_FUEL_TRIM_B1, StandardPid.LONG_TERM_FUEL_TRIM_B1,
        // Si la ECU no soporta 0146 no se muestra temperatura exterior (nunca se sustituye por la de admisión).
        StandardPid.AMBIENT_AIR_TEMP,
    )

    override suspend fun start() {
        if (job?.isActive == true) return
        job = scope.launch { runLoop() }
    }

    override suspend fun stop() {
        job?.cancel()
        job = null
        connection?.close()
        connection = null
        _connectionState.value = ConnectionState.Disconnected
        _snapshot.value = VehicleSnapshot.EMPTY
    }

    private suspend fun runLoop() {
        var attempt = 0
        while (currentCoroutineContext().isActive) {
            attempt++
            val transport = transportFactory()
            val conn = Elm327Connection(transport, log, clock)
            try {
                _connectionState.value = ConnectionState.Connecting(transport.description, attempt)
                transport.open()
                connection = conn
                val protocol = conn.initialize { step -> _connectionState.value = ConnectionState.Initializing(step) }
                _connectionState.value = ConnectionState.Initializing("Detectando PIDs soportados")
                _supportedPids.value = conn.detectSupportedPids()
                _connectionState.value = ConnectionState.Connected(
                    description = transport.description,
                    protocol = protocol?.label,
                )
                attempt = 0
                pollUntilFailure(conn)
            } catch (e: CancellationException) {
                conn.close()
                throw e
            } catch (e: Exception) {
                log.add(ObdLogEntry(clock(), ObdLogEntry.Direction.ERROR, e.message ?: e.toString()))
                _connectionState.value = ConnectionState.Failed(e.message ?: "Error de comunicación")
                _hondaLink.update { it.copy(drops = it.drops + 1, lastDrop = e.message ?: "Error de comunicación") }
            }
            conn.close()
            connection = null
            markStale()
            if (!config.autoReconnect) return
            val backoff = (2_000L shl (attempt - 1).coerceIn(0, 4)).coerceAtMost(config.maxReconnectDelayMs)
            _connectionState.value = ConnectionState.Reconnecting(attempt, backoff)
            delay(backoff)
        }
    }

    /** Conserva los últimos valores pero sin refrescar la marca de tiempo: la UI los mostrará como obsoletos. */
    private fun markStale() {
        // El contador de km no se conserva: con uno viejo el kilometraje sumaría de más.
        _snapshot.update { it.copy(source = DataSourceType.OBD_BLUETOOTH, distanceSinceClearKm = null) }
    }

    private suspend fun pollUntilFailure(conn: Elm327Connection) {
        var cycle = 0
        var consecutiveFailures = 0
        var emptyCycles = 0
        val honda = if (conn.protocol == Elm327Protocol.ISO_15765_4_CAN_29_500) HondaLivePoller(clock) else null
        var nextHondaMs = 0L
        val supported = _supportedPids.value
        while (true) {
            if (pollingPaused) {
                delay(100)
                continue
            }
            val pids = buildList {
                addAll(fastPids.filter { it.pidNumber in supported })
                if (cycle % config.slowEveryNCycles == 0) addAll(slowPids.filter { it.pidNumber in supported })
            }
            var decodedThisCycle = 0
            for (pid in pids) {
                val response = conn.execute(pid.command)
                if (response is Elm327Response.Timeout || response is Elm327Response.Error) {
                    consecutiveFailures++
                    if (consecutiveFailures >= config.maxConsecutiveFailures) {
                        throw ObdTransportException("Se perdió la comunicación con el adaptador")
                    }
                    continue
                }
                consecutiveFailures = 0
                Elm327ResponseParser.decodePid(response, pid)?.let {
                    applyValue(pid, it)
                    decodedThisCycle++
                }
            }
            // Si nada útil llegó en toda la vuelta, el encabezado pudo quedar mal: se regresa al normal.
            if (pids.isNotEmpty() && decodedThisCycle == 0) {
                emptyCycles++
                if (emptyCycles >= 2) {
                    conn.restoreDefaultHeader()
                    emptyCycles = 0
                }
            } else {
                emptyCycles = 0
            }
            if (cycle % config.slowEveryNCycles == 0) pollSlowExtras(conn, supported)
            if (cycle % config.distanceEveryNCycles == 0) pollDistance(conn, supported)
            if (honda != null) {
                val stopped = isStopped()
                // Con el sondeo normal atrasado primero se pone al corriente lo principal.
                if (clock() >= nextHondaMs && decodedThisCycle > 0) {
                    val started = clock()
                    pollHonda(conn, honda, stopped)
                    val rest = (clock() - started) * if (stopped) config.hondaRestStopped else config.hondaRestMoving
                    nextHondaMs = clock() + maxOf(rest, config.hondaMinRestMs)
                }
                _snapshot.update { honda.applyTo(it, isStopped()) }
            }
            cycle++
            delay(config.fastIntervalMs)
        }
    }

    /** Sin velocidad conocida se trata como en movimiento. */
    private fun isStopped(): Boolean = _snapshot.value.speedKmh?.let { it < 1.0 } == true

    /** Que un dato Honda no conteste no cuenta como pérdida del adaptador. */
    private suspend fun pollHonda(conn: Elm327Connection, honda: HondaLivePoller, stopped: Boolean) {
        val did = honda.nextDid() ?: return
        val header = honda.header
        val started = clock()
        val command = "22" + did.toString(16).uppercase().padStart(4, '0')
        val response = conn.executeDirect(header, EcuRoute.PCM_29.receiveFilter!!, listOf(command), HONDA_TIMEOUT_MS).single()
        honda.onResponse(did, response, stopped)
        val raw = when (response) {
            is Elm327Response.Data -> response.lines
            Elm327Response.NoData -> listOf("NO DATA")
            is Elm327Response.Error -> listOf(response.raw)
            is Elm327Response.Timeout -> listOf("Sin respuesta en ${response.timeoutMs} ms")
        }
        val ok = HondaLiveDecoder.message(response, did) != null
        _hondaLink.update {
            it.copy(
                asked = it.asked + 1, answered = it.answered + if (ok) 1 else 0,
                last = it.last + (command to HondaExchange("ATSH$header", clock() - started, ok, raw)),
            )
        }
    }

    /**
     * De este contador depende el kilometraje guardado, así que un cambio sólo se acepta
     * si dos lecturas seguidas coinciden (una respuesta dañada no debe moverlo).
     */
    private suspend fun pollDistance(conn: Elm327Connection, supported: Set<Int>) {
        val pid = StandardPid.DISTANCE_SINCE_CLEAR
        if (pid.pidNumber !in supported) return
        suspend fun read(): Int? = Elm327ResponseParser.decodePid(conn.execute(pid.command), pid)?.toInt()
        val first = read() ?: return
        if (first == _snapshot.value.distanceSinceClearKm) return
        val second = read() ?: return
        if (second - first in 0..1) applyValue(pid, second.toDouble())
    }

    private suspend fun pollSlowExtras(conn: Elm327Connection, supported: Set<Int>) {
        if (0x01 in supported) {
            Elm327ResponseParser.parseMonitorStatus(conn.execute("0101"))?.let { status ->
                _snapshot.update {
                    it.copy(checkEngineOn = status.milOn, reportedDtcCount = status.dtcCount, timestampMs = clock())
                }
            }
        }
        // Voltaje medido por el adaptador en el pin 16 del conector OBD2.
        Elm327ResponseParser.parseAdapterVoltage(conn.execute("ATRV"))?.let { v ->
            _snapshot.update { it.copy(adapterVoltage = v, timestampMs = clock()) }
        }
    }

    private fun applyValue(pid: StandardPid, value: Double) {
        _snapshot.update { s ->
            val updated = when (pid) {
                StandardPid.ENGINE_RPM -> s.copy(rpm = value, engineRunning = value > 300.0)
                StandardPid.VEHICLE_SPEED -> s.copy(speedKmh = value)
                StandardPid.THROTTLE_POSITION -> s.copy(throttlePercent = value)
                StandardPid.ENGINE_LOAD -> s.copy(engineLoadPercent = value)
                StandardPid.COOLANT_TEMP -> s.copy(coolantTempC = value)
                StandardPid.INTAKE_AIR_TEMP -> s.copy(intakeAirTempC = value)
                StandardPid.INTAKE_MANIFOLD_PRESSURE -> s.copy(manifoldPressureKpa = value)
                StandardPid.FUEL_LEVEL -> s.copy(fuelLevelPercent = value)
                StandardPid.CONTROL_MODULE_VOLTAGE -> s.copy(controlModuleVoltage = value)
                StandardPid.MAF_AIR_FLOW -> s.copy(
                    mafGramsPerSecond = value,
                    fuelRateLitersPerHour = RangeEstimator.fuelRateFromMaf(value),
                )
                StandardPid.ENGINE_OIL_TEMP -> s.copy(oilTempC = value)
                StandardPid.DISTANCE_SINCE_CLEAR -> s.copy(distanceSinceClearKm = value.toInt())
                StandardPid.AMBIENT_AIR_TEMP -> s.copy(outsideTempC = value)
                StandardPid.SHORT_TERM_FUEL_TRIM_B1 -> s.copy(shortTermFuelTrimPercent = value)
                StandardPid.LONG_TERM_FUEL_TRIM_B1 -> s.copy(longTermFuelTrimPercent = value)
            }
            updated.copy(source = DataSourceType.OBD_BLUETOOTH, timestampMs = clock())
        }
    }

    /**
     * Lee un dato propio del fabricante (servicio 0x22, sólo lectura).
     * Con [target] físico se cambia el encabezado sólo para esta consulta.
     */
    suspend fun readEnhanced(target: EcuTarget, did: Int): EnhancedReadResult {
        val conn = connection
        if (conn == null || !_connectionState.value.isConnected) {
            return EnhancedReadResult.Failure("Sin conexión con el adaptador OBD2")
        }
        val command = "22" + did.toString(16).uppercase().padStart(4, '0')
        val header = target.header
        val response = if (header == null) {
            conn.execute(command, ENHANCED_TIMEOUT_MS)
        } else {
            val protocol = conn.protocol
            if (protocol != Elm327Protocol.ISO_15765_4_CAN_11_500 && protocol != Elm327Protocol.ISO_15765_4_CAN_11_250) {
                return EnhancedReadResult.Failure("La consulta por ECU sólo está disponible en CAN de 11 bits")
            }
            conn.executeWithHeader(header, command, ENHANCED_TIMEOUT_MS)
        }
        return EnhancedResponseParser.parse(response, did)
    }

    /** Lee un identificador Honda por una ruta concreta (11 o 29 bits). */
    /** true si el auto conectado habla CAN de 29 bits. */
    val is29BitBus: Boolean get() = connection?.is29BitBus == true

    suspend fun readOnRoute(route: EcuRoute, did: Int): EnhancedReadResult {
        val conn = connection
        if (conn == null || !_connectionState.value.isConnected) {
            return EnhancedReadResult.Failure("Sin conexión con el adaptador OBD2")
        }
        val protocol = conn.protocol
        if (protocol != Elm327Protocol.ISO_15765_4_CAN_11_500 && protocol != Elm327Protocol.ISO_15765_4_CAN_29_500) {
            return EnhancedReadResult.Failure("Las consultas Honda necesitan CAN a 500 kbps")
        }
        if (route == EcuRoute.PCM_11 && protocol != Elm327Protocol.ISO_15765_4_CAN_11_500) {
            return EnhancedReadResult.Failure("La ruta 7E0 necesita CAN de 11 bits")
        }
        val command = "22" + did.toString(16).uppercase().padStart(4, '0')
        val response = conn.executeOnRoute(route, command, ENHANCED_TIMEOUT_MS)
        lastRawLines = when (response) {
            is Elm327Response.Data -> response.lines
            Elm327Response.NoData -> listOf("NO DATA")
            is Elm327Response.Error -> listOf(response.raw)
            is Elm327Response.Timeout -> listOf("(tiempo agotado)")
        }
        return EnhancedResponseParser.parse(response, did)
    }

    /** Líneas crudas que mandó el escáner en la última consulta Honda (para el reporte). */
    @Volatile var lastRawLines: List<String> = emptyList()
        private set

    /**
     * Prueba de velocidad: pide [pids] (modo 01) uno tras otro durante
     * [durationMs], con el sondeo normal en pausa. Sólo lectura y sólo con el
     * auto detenido (lo controla la pantalla).
     */
    suspend fun benchmark(pids: List<String>, durationMs: Long, onProgress: (Float) -> Unit = {}): BenchmarkResult? {
        val conn = connection ?: return null
        if (!_connectionState.value.isConnected) return null
        pollingPaused = true
        try {
            delay(300)
            // Por si una consulta anterior dejó otro encabezado puesto.
            conn.restoreDefaultHeader()
            val latencies = mutableListOf<Long>()
            var requests = 0
            var noData = 0
            var errors = 0
            var timeouts = 0
            val start = clock()
            var i = 0
            while (clock() - start < durationMs) {
                val pid = pids[i++ % pids.size]
                val t0 = clock()
                val r = conn.execute(pid, 1_000L)
                requests++
                when (r) {
                    is Elm327Response.Data -> latencies += clock() - t0
                    Elm327Response.NoData -> noData++
                    is Elm327Response.Error -> errors++
                    is Elm327Response.Timeout -> timeouts++
                }
                onProgress(((clock() - start).toFloat() / durationMs).coerceIn(0f, 1f))
            }
            return BenchmarkResult.from(clock() - start, latencies, requests, noData, errors, timeouts)
        } finally {
            pollingPaused = false
        }
    }

    override suspend fun readFreezeFrame(): FreezeFrameResult {
        val conn = connection
        if (conn == null || !_connectionState.value.isConnected) {
            return FreezeFrameResult(null, "Sin conexión con el adaptador OBD2")
        }
        val trigger = conn.execute("020200")
        if (trigger is Elm327Response.NoData) return FreezeFrameResult(null, "La computadora no tiene foto de falla guardada")
        if (trigger is Elm327Response.Error || trigger is Elm327Response.Timeout) {
            return FreezeFrameResult(null, "La computadora no respondió al modo 02")
        }
        val code = Elm327ResponseParser.parseFreezeFrameDtc(trigger)
        val fields = listOf(
            FreezeFrameField.COOLANT_TEMP to StandardPid.COOLANT_TEMP,
            FreezeFrameField.RPM to StandardPid.ENGINE_RPM,
            FreezeFrameField.SPEED to StandardPid.VEHICLE_SPEED,
            FreezeFrameField.ENGINE_LOAD to StandardPid.ENGINE_LOAD,
            FreezeFrameField.SHORT_TERM_FUEL_TRIM to StandardPid.SHORT_TERM_FUEL_TRIM_B1,
            FreezeFrameField.LONG_TERM_FUEL_TRIM to StandardPid.LONG_TERM_FUEL_TRIM_B1,
            FreezeFrameField.MAP to StandardPid.INTAKE_MANIFOLD_PRESSURE,
            FreezeFrameField.INTAKE_AIR_TEMP to StandardPid.INTAKE_AIR_TEMP,
            FreezeFrameField.THROTTLE to StandardPid.THROTTLE_POSITION,
        )
        val values = buildMap {
            for ((field, pid) in fields) {
                val response = conn.execute("02" + pid.pid + "00")
                Elm327ResponseParser.decodeFreezeFramePid(response, pid)?.let { put(field, it) }
            }
        }
        if (code == null && values.isEmpty()) return FreezeFrameResult(null, "La computadora no tiene foto de falla guardada")
        return FreezeFrameResult(FreezeFrame(code, values, type, clock()))
    }

    override suspend fun clearTroubleCodes(confirmation: ClearCodesConfirmation): ClearCodesResult {
        val conn = connection
        if (conn == null || !_connectionState.value.isConnected) {
            return ClearCodesResult(false, "Sin conexión con el adaptador OBD2", type, clock())
        }
        val response = conn.clearTroubleCodes(confirmation)
        val ok = Elm327ResponseParser.isClearCodesAccepted(response)
        // El borrado pone en cero el contador de km: se vuelve a leer.
        if (ok) _snapshot.update { it.copy(distanceSinceClearKm = null) }
        val message = when {
            ok -> "Códigos borrados. Si la falla sigue presente, la luz volverá a encender."
            response is Elm327Response.Data && response.lines.any { it.replace(" ", "").startsWith("7F04") } ->
                "La computadora rechazó el borrado (apaga el motor y deja la llave en ON)."
            response is Elm327Response.Timeout -> "La computadora no respondió al borrado"
            response is Elm327Response.NoData -> "La computadora no respondió al borrado"
            response is Elm327Response.Error -> response.type.description
            else -> "Respuesta no reconocida al borrado"
        }
        return ClearCodesResult(ok, message, type, clock())
    }

    override suspend fun readTroubleCodes(): DtcReadResult {
        val conn = connection
        if (conn == null || !_connectionState.value.isConnected) {
            return DtcReadResult(
                codes = emptyList(),
                errorMessage = "Sin conexión con el adaptador OBD2",
                source = type,
                timestampMs = clock(),
            )
        }
        val isCan = conn.protocol?.isCan ?: true
        val codes = mutableListOf<DiagnosticTroubleCode>()
        val unsupported = mutableSetOf<DtcKind>()
        var error: String? = null
        for (kind in DtcKind.entries) {
            when (val response = conn.execute(kind.obdMode, timeoutMs = 3_000L)) {
                is Elm327Response.Data -> codes += Elm327ResponseParser.parseTroubleCodes(response, kind, isCan)
                Elm327Response.NoData -> Unit // Sin códigos de este tipo.
                is Elm327Response.Error ->
                    if (response.type == Elm327ErrorType.UNKNOWN_COMMAND) unsupported += kind
                    else error = response.type.description
                is Elm327Response.Timeout -> error = "Tiempo agotado leyendo códigos ${kind.label.lowercase()}"
            }
        }
        var airbagStatus = ModuleReadStatus.NOT_READ
        if (conn.protocol == Elm327Protocol.ISO_15765_4_CAN_29_500) {
            for (header in HondaAirbag.HEADERS) {
                val airbag = conn.executeDirect(
                    header, HondaAirbag.RECEIVE_FILTER, listOf(HondaAirbag.READ_CODES), ENHANCED_TIMEOUT_MS,
                ).single().let(HondaAirbag::parse)
                airbagStatus = airbag.status
                codes += airbag.codes
                if (airbagStatus != ModuleReadStatus.NO_RESPONSE) break
            }
        }
        return DtcReadResult(codes, unsupported, error, type, clock(), airbagStatus)
    }

    companion object {
        const val ENHANCED_TIMEOUT_MS = 2_000L
        /** El escáner del auto tarda cerca de 1 s por bloque; cortarlo antes daba siempre N/D. */
        private const val HONDA_TIMEOUT_MS = 2_200L
    }
}
