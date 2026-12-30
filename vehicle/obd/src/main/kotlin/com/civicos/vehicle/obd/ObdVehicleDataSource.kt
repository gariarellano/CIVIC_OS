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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

data class ObdPollingConfig(
    /** Descanso del escáner por cada cinco consultas comunes; se reparte entre los turnos. */
    val fastIntervalMs: Long = 250L,
    /**
     * Descanso entre datos Honda (palanca, freno, A/C, transmisión), en veces lo que tardó el último:
     * así un escáner lento no deja sin turno a las RPM y la velocidad. En movimiento pesan más.
     */
    val hondaRestStopped: Double = 1.0,
    val hondaRestMoving: Double = 2.0,
    val hondaMinRestMs: Long = 500L,
    /**
     * Atajos de la 0.13.2: agrupar datos, cortar la espera y varias consultas Honda seguidas. Apagados:
     * en el Civic salieron más «datos obsoletos» con ellos. Falta medir en el auto cuál lo causa.
     */
    val shortcuts: Boolean = false,
    /** Descanso mínimo de los datos Honda cuando el escáner se quedó sin contestar uno. */
    val hondaRestAfterTimeoutMs: Long = 5_000L,
    val autoReconnect: Boolean = true,
    val maxConsecutiveFailures: Int = 3,
    val maxReconnectDelayMs: Long = 30_000L,
)

/** Atajos para los datos comunes. [quick]: no esperar a más computadoras. [grouped]: varios por consulta. */
data class ReadMode(val quick: Boolean, val grouped: Boolean) {
    fun groups(pids: List<StandardPid>): List<List<StandardPid>> =
        if (grouped) Elm327ResponseParser.groupPids(pids) else pids.map { listOf(it) }

    fun command(group: List<StandardPid>): String = "01" + group.joinToString("") { it.pid } + if (quick) "1" else ""

    val label: String get() = when {
        quick && grouped -> "varios juntos y sin espera"
        grouped -> "varios juntos"
        quick -> "sin espera"
        else -> "normal, uno por uno"
    }

    companion object {
        val SAFE = ReadMode(quick = false, grouped = false)
        val ALL = listOf(SAFE, ReadMode(quick = true, grouped = false), ReadMode(quick = false, grouped = true), ReadMode(quick = true, grouped = true))
    }
}

/** Formas de recibir un bloque Honda largo que se comparan en el Laboratorio. */
enum class BlockMode(
    val label: String,
    val suffix: String = "",
    val setup: List<String> = emptyList(),
    val reset: List<String> = emptyList(),
    val stopEarly: Boolean = false,
) {
    NORMAL("Normal"),
    EARLY("Cortar al llegar", stopEarly = true),
    COUNTED("Avisar que son 9", suffix = "9"),
    SPACED_20("Pausa de 20 ms", setup = listOf("ATFCSH18DA0EF1", "ATFCSD300014", "ATFCSM1"), reset = listOf("ATFCSM0")),
    SPACED_60(
        "Pausa de 60 ms", setup = listOf("ATFCSH18DA0EF1", "ATFCSD30003C", "ATFCSM1", "ATST96"), reset = listOf("ATFCSM0", "ATST32"),
    ),
}

data class ScannerReport(val standard: List<Standard>, val blocks: List<Block>) {
    data class Standard(val mode: ReadMode, val valuesPerSecond: Double, val valid: Int, val asked: Int)
    /** [frames]: partes que llegaron en promedio, de 9. [useful]: veces que llegó la que trae el dato. */
    data class Block(
        val mode: BlockMode, val did: Int, val accepted: Boolean, val averageMs: Double?, val frames: Double?, val useful: Int, val reads: Int,
    )
}

/** Última respuesta a una consulta Honda, tal como llegó. */
data class HondaExchange(val header: String, val durationMs: Long, val understood: Boolean, val useful: Boolean, val raw: List<String>)

data class HondaLinkStatus(
    val asked: Int = 0,
    val answered: Int = 0,
    /** Respuestas en las que llegó el pedazo que se necesitaba. */
    val useful: Int = 0,
    val totalMs: Long = 0,
    /** Cómo se piden los datos comunes con este escáner y cuántos llegan por segundo. */
    val readMode: ReadMode = ReadMode.SAFE,
    val standardPerSecond: Double? = null,
    val rpmPerSecond: Double? = null,
    val last: Map<String, HondaExchange> = emptyMap(),
    /** Veces que se perdió la conexión desde que se abrió la app, y por qué la última. */
    val drops: Int = 0,
    val lastDrop: String? = null,
    /** Veces que pasaron más de 5 s sin un dato nuevo, la pausa más larga y a qué se debió ésa. */
    val gaps: Int = 0,
    val longestGapMs: Long = 0,
    val longestGapCause: String? = null,
) {
    val averageMs: Long? get() = if (asked == 0) null else totalMs / asked
}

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
    /** Los atajos fallaron con este escáner: no se vuelven a probar hasta reiniciar la conexión a mano. */
    private var shortcutsFailed = false
    private var droppedAtMs = 0L
    /** Última vez que el sondeo estuvo en pausa a propósito (mediciones): no cuenta como dato obsoleto. */
    private var pausedAtMs = 0L
    @Volatile private var connection: Elm327Connection? = null

    override suspend fun start() {
        if (job?.isActive == true) return
        shortcutsFailed = false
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
            val conn = Elm327Connection(transport, log, config.shortcuts, clock)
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
                droppedAtMs = clock()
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
        var consecutiveFailures = 0
        var emptyTurns = 0
        val honda = if (conn.protocol == Elm327Protocol.ISO_15765_4_CAN_29_500) HondaLivePoller(clock) else null
        var nextHondaMs = 0L
        val supported = _supportedPids.value
        val schedule = StandardSchedule(clock, supported)
        val rpm = StandardPid.ENGINE_RPM.takeIf { it.pidNumber in supported }
        var mode = chooseReadMode(conn, supported)
        var misses = 0
        _hondaLink.update { it.copy(readMode = mode) }
        var windowStart = clock()
        var decodedInWindow = 0
        var rpmInWindow = 0
        // Cada turno pide las RPM y, después, una sola cosa más: un dato Honda o el dato común más atrasado.
        while (true) {
            if (pollingPaused) {
                pausedAtMs = clock()
                delay(100)
                continue
            }
            val turnStart = clock()
            // Sin respuestas en el turno anterior, primero se recupera lo principal.
            val hondaTurn = honda != null && turnStart >= nextHondaMs && emptyTurns == 0
            val item = if (hondaTurn) null else schedule.next()
            val pids = listOfNotNull(rpm, item?.pid?.takeIf { item != StandardSchedule.Item.DISTANCE })
            val decoded = mutableSetOf<StandardPid>()
            val turnMode = mode
            for (group in turnMode.groups(pids)) {
                var response = conn.execute(turnMode.command(group))
                var values = Elm327ResponseParser.decodeGroup(response, group)
                if (turnMode != ReadMode.SAFE) {
                    if (values.size == group.size) {
                        if (misses > 0) misses--
                    } else {
                        // Se vuelve a pedir de la forma segura; si los atajos fallan seguido, ya no se usan.
                        misses += MISS_WEIGHT
                        if (misses >= MAX_MISSES) {
                            mode = ReadMode.SAFE
                            shortcutsFailed = true
                            _hondaLink.update { it.copy(readMode = mode) }
                        }
                        values = buildMap {
                            for (pid in group) {
                                response = conn.execute(pid.command)
                                Elm327ResponseParser.decodePid(response, pid)?.let { put(pid, it) }
                                if (response is Elm327Response.Timeout) break
                            }
                        }
                    }
                }
                if (values.isEmpty() && (response is Elm327Response.Timeout || response is Elm327Response.Error)) {
                    consecutiveFailures++
                    if (consecutiveFailures >= config.maxConsecutiveFailures) {
                        throw ObdTransportException("Se perdió la comunicación con el adaptador")
                    }
                    continue
                }
                consecutiveFailures = 0
                values.forEach { (pid, value) -> applyValue(pid, value) }
                decoded += values.keys
            }
            if (item != null) {
                val answered = when (item) {
                    StandardSchedule.Item.ADAPTER_VOLTAGE -> pollAdapterVoltage(conn)
                    StandardSchedule.Item.CHECK_ENGINE -> pollCheckEngine(conn)
                    StandardSchedule.Item.DISTANCE -> pollDistance(conn)
                    else -> item.pid in decoded
                }
                schedule.onAsked(item, turnStart, answered)
            }
            // Si nada útil llegó en varios turnos, el encabezado pudo quedar mal: se regresa al normal.
            if (pids.isNotEmpty() && decoded.isEmpty()) {
                emptyTurns++
                if (emptyTurns >= MAX_EMPTY_TURNS) {
                    conn.restoreDefaultHeader()
                    emptyTurns = 0
                }
            } else {
                emptyTurns = 0
            }
            if (honda != null) {
                // Con el sondeo normal atrasado primero se pone al corriente lo principal.
                if (hondaTurn && emptyTurns == 0) {
                    val stopped = isStopped()
                    val started = clock()
                    pollHonda(conn, honda, stopped)
                    val rest = (clock() - started) * if (stopped) config.hondaRestStopped else config.hondaRestMoving
                    val stuck = conn.lastProblem?.let { it.first >= started } == true
                    nextHondaMs = clock() + maxOf(rest.toLong(), if (stuck) config.hondaRestAfterTimeoutMs else config.hondaMinRestMs)
                }
                _snapshot.update { honda.applyTo(it, isStopped()) }
            }
            decodedInWindow += decoded.size
            if (StandardPid.ENGINE_RPM in decoded) rpmInWindow++
            val window = clock() - windowStart
            if (window >= RATE_WINDOW_MS) {
                val perSecond = decodedInWindow * 1000.0 / window
                val rpmRate = rpmInWindow * 1000.0 / window
                _hondaLink.update { it.copy(standardPerSecond = perSecond, rpmPerSecond = rpmRate) }
                windowStart = clock()
                decodedInWindow = 0
                rpmInWindow = 0
            }
            // El mismo descanso total de antes, repartido: cinco consultas seguidas tenían un intervalo completo.
            val rest = config.fastIntervalMs * QUERIES_PER_TURN / QUERIES_PER_INTERVAL
            // Con atajos el intervalo es de turno a turno: si éste ya tardó más, no se espera otra vez completo.
            delay((if (config.shortcuts) rest - (clock() - turnStart) else rest).coerceAtLeast(MIN_PAUSE_MS))
        }
    }

    /** Sin velocidad conocida se trata como en movimiento. */
    private fun isStopped(): Boolean = _snapshot.value.speedKmh?.let { it < 1.0 } == true

    /**
     * Uno o varios datos Honda seguidos, según el tiempo que haya. Que uno no conteste no cuenta como
     * pérdida del adaptador.
     */
    private suspend fun pollHonda(conn: Elm327Connection, honda: HondaLivePoller, stopped: Boolean) {
        val burstStart = clock()
        val header = honda.header
        var did = honda.nextDid() ?: return
        val problem = conn.direct(header, EcuRoute.PCM_29.receiveFilter!!) { ask ->
            for (n in 1..HONDA_MAX_PER_BURST) {
                val started = clock()
                val current = did
                val enough: ((String) -> Boolean)? =
                    if (config.shortcuts) { text -> HondaLiveDecoder.enough(text, current, withBrake = stopped) } else null
                val response = ask("22" + current.toString(16).uppercase().padStart(4, '0'), HONDA_TIMEOUT_MS, enough)
                honda.onResponse(current, response, stopped)
                recordHonda(current, header, response, clock() - started)
                // Tras una falla, o si ya se llevó su tiempo, sigue lo principal.
                val more = config.shortcuts && n < HONDA_MAX_PER_BURST && clock() - burstStart < HONDA_BURST_MS
                if (!more || HondaLiveDecoder.message(response, current) == null) break
                did = honda.nextDid(sameBurst = true) ?: break
            }
        }
        if (problem != null) {
            honda.onResponse(did, problem, stopped)
            recordHonda(did, header, problem, clock() - burstStart)
        }
    }

    private fun recordHonda(did: Int, header: String, response: Elm327Response, durationMs: Long) {
        val m = HondaLiveDecoder.message(response, did)
        val exchange = HondaExchange(
            "ATSH$header", durationMs, understood = m != null, useful = m != null && HondaLiveDecoder.hasUsefulBytes(m, did), raw = response.rawLines(),
        )
        _hondaLink.update {
            it.copy(
                asked = it.asked + 1, answered = it.answered + if (exchange.understood) 1 else 0, useful = it.useful + if (exchange.useful) 1 else 0,
                totalMs = it.totalMs + durationMs,
                last = it.last + ("22" + did.toString(16).uppercase().padStart(4, '0') to exchange),
            )
        }
    }

    private fun Elm327Response.rawLines(): List<String> = when (this) {
        is Elm327Response.Data -> lines
        Elm327Response.NoData -> listOf("NO DATA")
        is Elm327Response.Error -> listOf(raw)
        is Elm327Response.Timeout -> listOf("Sin respuesta en $timeoutMs ms")
    }

    /**
     * Mide qué atajos aguanta este escáner con las RPM y la velocidad. Un 1 al final ("010C1") le dice
     * que no espere a más computadoras, y "010C0D" pide los dos datos juntos. No todos los clones los
     * entienden: un atajo se queda sólo si contesta bien todas las veces y de verdad tarda menos.
     */
    private suspend fun chooseReadMode(conn: Elm327Connection, supported: Set<Int>): ReadMode {
        val pids = listOf(StandardPid.ENGINE_RPM, StandardPid.VEHICLE_SPEED)
        if (!config.shortcuts || shortcutsFailed || pids.any { it.pidNumber !in supported }) return ReadMode.SAFE
        var best = ReadMode.SAFE
        var bestMs = timeOf(conn, best, pids) ?: return ReadMode.SAFE
        for (mode in ReadMode.ALL.drop(1)) {
            val ms = timeOf(conn, mode, pids) ?: continue
            if (ms + MIN_GAIN_MS <= bestMs) {
                best = mode
                bestMs = ms
            }
        }
        return best
    }

    /** Milisegundos por vuelta leyendo [pids], o null si alguna respuesta no sirvió. */
    private suspend fun timeOf(conn: Elm327Connection, mode: ReadMode, pids: List<StandardPid>): Long? {
        val start = clock()
        repeat(MODE_TEST_READS) {
            for (group in mode.groups(pids)) {
                if (Elm327ResponseParser.decodeGroup(conn.execute(mode.command(group)), group).size != group.size) return null
            }
        }
        return (clock() - start) / MODE_TEST_READS
    }

    /**
     * De este contador depende el kilometraje guardado, así que un cambio sólo se acepta
     * si dos lecturas seguidas coinciden (una respuesta dañada no debe moverlo).
     */
    private suspend fun pollDistance(conn: Elm327Connection): Boolean {
        val pid = StandardPid.DISTANCE_SINCE_CLEAR
        suspend fun read(): Int? = Elm327ResponseParser.decodePid(conn.execute(pid.command), pid)?.toInt()
        val first = read() ?: return false
        if (first == _snapshot.value.distanceSinceClearKm) return true
        val second = read() ?: return false
        if (second - first !in 0..1) return false
        applyValue(pid, second.toDouble())
        return true
    }

    /** Se llama justo antes de guardar un dato nuevo: anota si hubo una pausa que la pantalla mostró como obsoleta. */
    private fun noteGap() {
        val last = _snapshot.value.timestampMs
        val gap = clock() - last
        if (last <= 0L || gap <= VehicleSnapshot.DEFAULT_STALE_THRESHOLD_MS || pausedAtMs >= last) return
        val problem = connection?.lastProblem?.takeIf { it.first >= last }?.second
        val cause = if (droppedAtMs >= last) _hondaLink.value.lastDrop else problem
        _hondaLink.update {
            if (gap <= it.longestGapMs) it.copy(gaps = it.gaps + 1)
            else it.copy(gaps = it.gaps + 1, longestGapMs = gap, longestGapCause = cause ?: "causa no identificada")
        }
    }

    private suspend fun pollCheckEngine(conn: Elm327Connection): Boolean {
        val status = Elm327ResponseParser.parseMonitorStatus(conn.execute("0101")) ?: return false
        noteGap()
        _snapshot.update { it.copy(checkEngineOn = status.milOn, reportedDtcCount = status.dtcCount, timestampMs = clock()) }
        return true
    }

    /** Voltaje medido por el adaptador en el pin 16 del conector OBD2. */
    private suspend fun pollAdapterVoltage(conn: Elm327Connection): Boolean {
        val v = Elm327ResponseParser.parseAdapterVoltage(conn.execute("ATRV")) ?: return false
        noteGap()
        _snapshot.update { it.copy(adapterVoltage = v, timestampMs = clock()) }
        return true
    }

    private fun applyValue(pid: StandardPid, value: Double) {
        noteGap()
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

    /**
     * Compara, con el auto detenido, las formas de pedirle datos a este escáner: cuánto tarda cada una y
     * cuántas partes de un bloque Honda llegan. Sólo mide; no cambia cómo lee la app.
     */
    suspend fun measureScanner(onProgress: (Float) -> Unit = {}): ScannerReport? {
        val conn = connection ?: return null
        if (!_connectionState.value.isConnected) return null
        pollingPaused = true
        try {
            delay(300)
            conn.restoreDefaultHeader()
            val total = ReadMode.ALL.size + BlockMode.entries.size * BLOCK_DIDS.size
            var done = 0
            val pids = listOf(StandardPid.ENGINE_RPM, StandardPid.VEHICLE_SPEED)
            val standard = ReadMode.ALL.map { mode ->
                val start = clock()
                var values = 0
                repeat(MEASURE_STANDARD_READS) {
                    for (g in mode.groups(pids)) values += Elm327ResponseParser.decodeGroup(conn.execute(mode.command(g)), g).size
                }
                onProgress(++done / total.toFloat())
                ScannerReport.Standard(mode, values * 1000.0 / (clock() - start).coerceAtLeast(1), values, MEASURE_STANDARD_READS * pids.size)
            }
            val blocks = if (conn.protocol != Elm327Protocol.ISO_15765_4_CAN_29_500) emptyList() else BlockMode.entries.flatMap { mode ->
                BLOCK_DIDS.map { did ->
                    val block = measureBlock(conn, mode, did)
                    onProgress(++done / total.toFloat())
                    block
                }
            }
            return ScannerReport(standard, blocks)
        } catch (e: ObdTransportException) {
            return null
        } catch (e: CancellationException) {
            // Se detuvo a la mitad: el escáner se deja como estaba antes de seguir con lo normal.
            withContext(NonCancellable) { runCatching { conn.restoreDefaultHeader() } }
            throw e
        } finally {
            pollingPaused = false
        }
    }

    private suspend fun measureBlock(conn: Elm327Connection, mode: BlockMode, did: Int): ScannerReport.Block {
        val command = "22" + did.toString(16).uppercase().padStart(4, '0') + mode.suffix
        var accepted = true
        val times = mutableListOf<Long>()
        val frames = mutableListOf<Int>()
        var useful = 0
        suspend fun run(header: String) = conn.direct(header, EcuRoute.PCM_29.receiveFilter!!) { ask ->
            try {
                for (c in mode.setup) if (ask(c, Elm327Connection.DEFAULT_TIMEOUT_MS, null) !is Elm327Response.Data) accepted = false
                if (accepted) repeat(MEASURE_BLOCK_READS) {
                    val start = clock()
                    val enough: ((String) -> Boolean)? = if (mode.stopEarly) { text -> HondaLiveDecoder.enough(text, did, withBrake = false) } else null
                    val m = ask(command, HONDA_TIMEOUT_MS, enough)
                    times += clock() - start
                    val sparse = HondaLiveDecoder.message(m, did)
                    if (sparse != null && HondaLiveDecoder.hasUsefulBytes(sparse, did)) useful++
                    frames += (m as? Elm327Response.Data)?.lines?.count { it.replace(" ", "").startsWith("18DAF10E") } ?: 0
                }
            } finally {
                withContext(NonCancellable) { for (c in mode.reset) ask(c, Elm327Connection.DEFAULT_TIMEOUT_MS, null) }
            }
        }
        // Las mismas dos formas del encabezado que prueba el sondeo normal.
        var problem: Elm327Response? = null
        for (header in HondaLivePoller.HEADERS) {
            problem = run(header)
            if (problem == null) break
        }
        return ScannerReport.Block(mode, did, accepted && problem == null && frames.any { it > 0 }, times.averageOrNull(), frames.map { it.toLong() }.averageOrNull(), useful, times.size)
    }

    private fun List<Long>.averageOrNull(): Double? = if (isEmpty()) null else average()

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
        /** Pasado este tiempo ya no se pide otro dato Honda en la misma tanda. */
        private const val HONDA_BURST_MS = 700L
        private const val HONDA_MAX_PER_BURST = 3
        private const val MIN_PAUSE_MS = 20L
        private const val QUERIES_PER_TURN = 2
        private const val QUERIES_PER_INTERVAL = 5
        private const val MAX_EMPTY_TURNS = 3
        private const val MODE_TEST_READS = 3
        private const val MEASURE_STANDARD_READS = 10
        private const val MEASURE_BLOCK_READS = 5
        /** Palanca, y A/C: el dato de éste viene en la sexta parte, la que casi nunca llega. */
        private val BLOCK_DIDS = listOf(HondaLiveDecoder.LEVER_BRAKE, HondaLiveDecoder.AIR_CONDITIONING)
        private const val MIN_GAIN_MS = 10L
        /** Una falla pesa como 10 aciertos: con dos seguidas, o más de 1 de cada 10, se dejan los atajos. */
        private const val MISS_WEIGHT = 10
        private const val MAX_MISSES = 20
        private const val RATE_WINDOW_MS = 10_000L
    }
}
