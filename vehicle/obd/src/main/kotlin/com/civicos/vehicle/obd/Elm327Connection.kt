package com.civicos.vehicle.obd

import com.civicos.core.model.ClearCodesConfirmation
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sesión de comandos con un ELM327.
 *
 * - Cola de comandos: un [Mutex] justo (FIFO) garantiza que sólo un comando
 *   esté en vuelo y que se atiendan en orden de llegada.
 * - Control de tiempos de espera por comando.
 * - Toda orden pasa por [ReadOnlyCommandPolicy] antes de enviarse.
 * - Cada intercambio se registra en [ObdCommunicationLog].
 */
class Elm327Connection(
    private val transport: ObdTransport,
    private val log: ObdCommunicationLog,
    /** false: se vacía la entrada antes de cada comando, lo más seguro con un clon. */
    private val shortcuts: Boolean = false,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Último comando que se quedó sin respuesta: hora y descripción. */
    var lastProblem: Pair<Long, String>? = null
        private set

    private val queue = Mutex()
    private val readBuffer = ByteArray(512)

    /** Se mandó algo y todavía no llega su '>': el escáner puede seguir ocupado. */
    private var awaitingPrompt = false

    /**
     * Puede quedar texto viejo sin leer. Vaciar la entrada cuesta unos 30 ms por USB, así que sólo se
     * hace cuando algo no salió limpio, no antes de cada comando.
     */
    private var dirty = true

    /** Cortar la espera cuando ya llegó lo necesario. Se apaga si al escáner no le sienta bien. */
    private var earlyStopFailures = 0
    private var stoppedEarly = false
    val canStopEarly: Boolean get() = earlyStopFailures < MAX_EARLY_STOP_FAILURES

    var protocol: Elm327Protocol? = null
        private set
    var adapterVersion: String? = null
        private set

    val isOpen: Boolean get() = transport.isOpen

    /** true si el auto habla CAN de 29 bits (el Civic 2013 de Garibaldi lo hace). */
    val is29BitBus: Boolean
        get() = protocol == Elm327Protocol.ISO_15765_4_CAN_29_500 || protocol == Elm327Protocol.ISO_15765_4_CAN_29_250

    /**
     * Encabezado funcional normal del bus: 7DF en 11 bits y DB33F1 en 29 bits.
     * Antes siempre se regresaba a 7DF; en un bus de 29 bits eso deja al
     * escáner preguntando a una dirección que nadie escucha (todo NO DATA).
     */
    val defaultHeaderCommand: String
        get() = "ATSH" + if (is29BitBus) FUNCTIONAL_HEADER_29 else FUNCTIONAL_HEADER

    /** Regresa el encabezado y el filtro a los normales del bus. */
    suspend fun restoreDefaultHeader(): Elm327Response = queue.withLock {
        restoreLocked(listOf("ATH0", "ATCRA"))
        restoreLocked(listOf(defaultHeaderCommand))
        Elm327Response.Data(listOf("OK"))
    }

    /** Si uno de estos se pierde, el sondeo normal queda sordo: se repite una vez. */
    private suspend fun restoreLocked(commands: List<String>) {
        for (c in commands) {
            val followsStop = stoppedEarly
            val r = executeLocked(c, DEFAULT_TIMEOUT_MS)
            val rejected = (r as? Elm327Response.Error)?.type == Elm327ErrorType.UNKNOWN_COMMAND
            if (followsStop && r !is Elm327Response.Data) {
                // El corte le estorbó a este comando: se repite. Si pasa seguido, ya no se corta.
                executeLocked(c, DEFAULT_TIMEOUT_MS)
                continue
            }
            when {
                r is Elm327Response.Data -> Unit
                !rejected -> executeLocked(c, DEFAULT_TIMEOUT_MS)
                // Un clon que sólo entiende el encabezado completo, de 8 dígitos.
                c == "ATSH$FUNCTIONAL_HEADER_29" -> executeLocked("ATSH18$FUNCTIONAL_HEADER_29", DEFAULT_TIMEOUT_MS)
            }
        }
    }

    suspend fun execute(command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Elm327Response {
        val normalized = command.trim().uppercase()
        ReadOnlyCommandPolicy.requireAllowed(normalized)
        return queue.withLock { executeLocked(normalized, timeoutMs) }
    }

    /**
     * Envía [command] a una ECU concreta (encabezado CAN 11 bits, p. ej. 7E0)
     * y al terminar restaura el encabezado funcional 7DF. Todo ocurre dentro
     * de la misma reserva de la cola, así el sondeo normal nunca ve el
     * encabezado cambiado.
     */
    suspend fun executeWithHeader(header: String, command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Elm327Response {
        val setHeader = "ATSH" + header.trim().uppercase()
        val normalized = command.trim().uppercase()
        if (is29BitBus && header.trim().length == 3) {
            // Un encabezado de 11 bits no llega a nadie en un bus de 29 bits.
            return Elm327Response.NoData
        }
        ReadOnlyCommandPolicy.requireAllowed(setHeader)
        ReadOnlyCommandPolicy.requireAllowed(normalized)
        return queue.withLock {
            val headerResponse = executeLocked(setHeader, DEFAULT_TIMEOUT_MS)
            if (headerResponse !is Elm327Response.Data) return@withLock headerResponse
            try {
                executeLocked(normalized, timeoutMs)
            } finally {
                restoreLocked(listOf(defaultHeaderCommand))
            }
        }
    }

    /**
     * Envía [command] por una [route] Honda. En 11 bits sólo cambia el
     * encabezado. En 29 bits cambia el adaptador a ISO 15765-4 29 bits, fija
     * encabezado y filtro de respuesta, y al terminar regresa al protocolo y
     * encabezado normales. Todo dentro de una sola reserva de la cola.
     */
    suspend fun executeOnRoute(route: EcuRoute, command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Elm327Response {
        if (!route.is29Bit) {
            return if (route.header == FUNCTIONAL_HEADER) execute(command, timeoutMs) else executeWithHeader(route.header, command, timeoutMs)
        }
        val normalized = command.trim().uppercase()
        val setup = route.setupCommands
        val restoreProtocol = "ATSP" + (protocol?.code ?: '0')
        val optional = route.optionalSetupCommands
        val restoreHeader = defaultHeaderCommand
        val restore = listOf("ATFCSM0", "ATST32", "ATH0", "ATCRA", restoreProtocol, restoreHeader)
        (setup + optional + normalized + restore).forEach { ReadOnlyCommandPolicy.requireAllowed(it) }
        return queue.withLock {
            try {
                for (c in setup) {
                    val r = executeLocked(c, DEFAULT_TIMEOUT_MS)
                    if (r !is Elm327Response.Data) return@withLock r
                }
                for (c in optional) executeLocked(c, DEFAULT_TIMEOUT_MS)
                executeLocked(normalized, timeoutMs)
            } finally {
                restoreLocked(restore)
            }
        }
    }

    /**
     * Varias consultas seguidas a una sola computadora en un bus de 29 bits que
     * ya está activo. No cambia el protocolo, así que cuesta mucho menos que
     * [executeOnRoute] y sirve para el sondeo continuo. Regresa el encabezado y
     * el filtro normales antes de soltar la cola.
     */
    suspend fun executeDirect(
        header: String,
        receiveFilter: String,
        commands: List<String>,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): List<Elm327Response> {
        if (!is29BitBus) return commands.map { Elm327Response.NoData }
        commands.forEach { ReadOnlyCommandPolicy.requireAllowed(it) }
        val out = mutableListOf<Elm327Response>()
        val problem = direct(header, receiveFilter) { ask -> commands.mapTo(out) { ask(it, timeoutMs, null) } }
        return if (problem != null) commands.map { problem } else out
    }

    /**
     * Prepara el escáner para hablar con una sola computadora, deja que [block] haga sus consultas y
     * regresa todo a lo normal. Las consultas de un mismo bloque se ahorran los seis comandos de ida y
     * vuelta. Cada una puede traer una condición de "ya llegó lo que necesito" para no esperar de más.
     * Devuelve la respuesta que impidió prepararlo, o null si todo salió bien.
     */
    suspend fun direct(header: String, receiveFilter: String, block: suspend (ask: Ask) -> Unit): Elm327Response? {
        val setup = listOf("ATSH$header", "ATCRA$receiveFilter", "ATH1")
        val restore = listOf("ATH0", "ATCRA", defaultHeaderCommand)
        (setup + restore).forEach { ReadOnlyCommandPolicy.requireAllowed(it) }
        return queue.withLock {
            try {
                for (c in setup) {
                    val r = executeLocked(c, DEFAULT_TIMEOUT_MS)
                    if (r !is Elm327Response.Data) return@withLock r
                }
                block(
                    Ask { command, timeoutMs, enough ->
                        ReadOnlyCommandPolicy.requireAllowed(command)
                        executeLocked(command, timeoutMs, enough.takeIf { canStopEarly })
                    },
                )
                null
            } finally {
                restoreLocked(restore)
            }
        }
    }

    /** Una consulta dentro de [direct]. */
    fun interface Ask {
        suspend operator fun invoke(command: String, timeoutMs: Long, enough: ((String) -> Boolean)?): Elm327Response
    }

    /**
     * Borra los códigos de falla y apaga la luz Check Engine (modo 04).
     * Es el único comando que no es de lectura y sólo se envía con la
     * confirmación explícita del usuario. También reinicia los monitores de
     * emisiones (readiness).
     */
    suspend fun clearTroubleCodes(confirmation: ClearCodesConfirmation): Elm327Response {
        log.add(ObdLogEntry(clock(), ObdLogEntry.Direction.TX, "Borrado de códigos confirmado por el usuario (${confirmation.confirmedAtMs})"))
        return queue.withLock { executeLocked(CLEAR_CODES_COMMAND, CLEAR_TIMEOUT_MS) }
    }

    private suspend fun executeLocked(normalized: String, timeoutMs: Long, enough: ((String) -> Boolean)? = null): Elm327Response {
        val followsStop = stoppedEarly
        stoppedEarly = false
        val response = exchange(normalized, timeoutMs, enough)
        if (followsStop) noteEarlyStop(ok = response is Elm327Response.Data)
        return response
    }

    /** Una falla pesa como 10 aciertos: sólo se deja de cortar si falla seguido. */
    private fun noteEarlyStop(ok: Boolean) {
        earlyStopFailures = if (ok) (earlyStopFailures - 1).coerceAtLeast(0) else earlyStopFailures + 10
    }

    private suspend fun exchange(normalized: String, timeoutMs: Long, enough: ((String) -> Boolean)?): Elm327Response {
        if (awaitingPrompt) resync()
        val started = clock()
        log.add(ObdLogEntry(started, ObdLogEntry.Direction.TX, normalized))
        return try {
            if (dirty || !shortcuts) transport.clearInput()
            dirty = false
            awaitingPrompt = true
            transport.write("$normalized\r".toByteArray(Charsets.US_ASCII))
            val raw = withTimeout(timeoutMs) { readUntilPrompt(enough) }
            awaitingPrompt = false
            val elapsed = clock() - started
            log.add(ObdLogEntry(clock(), ObdLogEntry.Direction.RX, raw.trim().replace("\r", " | "), elapsed))
            val response = Elm327ResponseParser.parse(raw, normalized)
            if (stoppedEarly || !answers(response, normalized)) dirty = true
            response
        } catch (e: TimeoutCancellationException) {
            if (stoppedEarly) noteEarlyStop(ok = false)
            stoppedEarly = false
            lastProblem = clock() to "sin respuesta a $normalized"
            log.add(ObdLogEntry(clock(), ObdLogEntry.Direction.ERROR, "Tiempo de espera agotado ($timeoutMs ms) para $normalized"))
            Elm327Response.Timeout(normalized, timeoutMs)
        }
    }

    /** Si la respuesta es de otra pregunta, quedó algo atrasado en la entrada y hay que vaciarla. */
    private fun answers(response: Elm327Response, command: String): Boolean {
        val lines = (response as? Elm327Response.Data)?.lines?.map { it.replace(" ", "") } ?: return false
        return when {
            command == "ATZ" -> false
            command.startsWith("01") && command.length >= 4 -> lines.any { it.contains("41" + command.substring(2, 4)) }
            command.startsWith("22") -> lines.any { it.contains("62" + command.substring(2, 6)) }
            INFO_COMMANDS.any(command::startsWith) -> lines.none { it == "OK" }
            command.startsWith("AT") -> lines.any { it.contains("OK") }
            else -> true
        }
    }

    /**
     * El comando anterior no terminó a tiempo. Mandar otro encima lo perdería o le mezclaría la
     * respuesta. Un espacio hace que el ELM327 suelte lo que hacía; si ya estaba libre, lo ignora.
     */
    private suspend fun resync() {
        transport.write(" ".toByteArray(Charsets.US_ASCII))
        val recovered = withTimeoutOrNull(RESYNC_TIMEOUT_MS) { readUntilPrompt() } != null
        awaitingPrompt = false
        dirty = true
        log.add(ObdLogEntry(clock(), ObdLogEntry.Direction.INFO, if (recovered) "Escáner libre otra vez" else "El escáner sigue sin contestar"))
    }

    private suspend fun readUntilPrompt(enough: ((String) -> Boolean)? = null): String {
        val sb = StringBuilder()
        while (true) {
            val count = transport.read(readBuffer)
            if (count < 0) throw ObdTransportException("El adaptador cerró la conexión")
            if (count == 0) continue
            sb.append(String(readBuffer, 0, count, Charsets.US_ASCII))
            if (sb.contains('>')) return sb.substring(0, sb.indexOf(">"))
            if (enough != null && !stoppedEarly && enough(sb.toString())) {
                // Un espacio hace que el ELM327 deje de esperar más tramas; el clon que lo ignore termina normal.
                stoppedEarly = true
                transport.write(" ".toByteArray(Charsets.US_ASCII))
            }
        }
    }

    /**
     * Secuencia de inicialización estándar. Devuelve el protocolo detectado.
     * Lanza [ObdTransportException] si el adaptador o la ECU no responden.
     */
    suspend fun initialize(onStep: (String) -> Unit = {}): Elm327Protocol? {
        onStep("Reiniciando adaptador (ATZ)")
        var reset = execute("ATZ", RESET_TIMEOUT_MS)
        if (reset is Elm327Response.Timeout) {
            // Algunos clones se quedan mudos al reabrir el puerto y despiertan al repetir ATRV.
            onStep("Despertando el adaptador")
            if (execute("ATRV") !is Elm327Response.Timeout || execute("ATRV") !is Elm327Response.Timeout) {
                reset = execute("ATZ", RESET_TIMEOUT_MS)
            }
        }
        if (reset is Elm327Response.Timeout) throw ObdTransportException("El adaptador no respondió a ATZ")
        adapterVersion = (reset as? Elm327Response.Data)?.lines?.firstOrNull { it.contains("ELM") }

        for ((cmd, step) in listOf(
            "ATE0" to "Desactivando eco",
            "ATL0" to "Desactivando saltos de línea",
            "ATS0" to "Desactivando espacios",
            "ATH0" to "Desactivando encabezados",
            "ATAT1" to "Tiempos adaptativos",
            "ATSP0" to "Protocolo automático",
        )) {
            onStep(step)
            val r = execute(cmd)
            if (r is Elm327Response.Timeout) throw ObdTransportException("Sin respuesta a $cmd")
        }

        onStep("Buscando protocolo del vehículo (0100)")
        var probe = execute("0100", PROTOCOL_SEARCH_TIMEOUT_MS)
        if (probe !is Elm327Response.Data) {
            // La búsqueda automática a veces falla en el Civic; se intenta directo con su protocolo.
            onStep("Probando CAN de 29 bits")
            if (execute("ATSP7") is Elm327Response.Data) {
                val direct = execute("0100", PROTOCOL_SEARCH_TIMEOUT_MS)
                if (direct is Elm327Response.Data) probe = direct
            }
        }
        when (probe) {
            is Elm327Response.Data -> Unit
            is Elm327Response.Error -> throw ObdTransportException(probe.type.description)
            Elm327Response.NoData -> throw ObdTransportException("La ECU no respondió (¿encendido en ON?)")
            is Elm327Response.Timeout -> throw ObdTransportException("Tiempo agotado buscando protocolo")
        }

        onStep("Consultando protocolo (ATDPN)")
        var dpn = readProtocolNumber()
        if (dpn == null) dpn = readProtocolNumber()
        protocol = dpn?.let { Elm327Protocol.fromDpn(it) }
        if (protocol == Elm327Protocol.ISO_15765_4_CAN_29_500 && dpn!!.startsWith("A")) {
            // Ya encontrado, se deja fijo: en automático, un dato sin respuesta puede hacer que el
            // escáner vuelva a buscar por todos los protocolos y deje de contestar varios segundos.
            onStep("Fijando el protocolo")
            if (execute("ATSP7") !is Elm327Response.Data || execute("0100", PROTOCOL_SEARCH_TIMEOUT_MS) !is Elm327Response.Data) {
                execute("ATSP0")
                execute("0100", PROTOCOL_SEARCH_TIMEOUT_MS)
            }
        }
        return protocol
    }

    private suspend fun readProtocolNumber(): String? = (execute("ATDPN") as? Elm327Response.Data)?.lines?.firstOrNull()

    /** Consulta 0100, 0120... hasta 01C0 encadenadas y devuelve los PIDs soportados por el vehículo. */
    suspend fun detectSupportedPids(): Set<Int> {
        val supported = mutableSetOf<Int>()
        var base = 0x00
        while (base <= 0xC0) {
            val command = "01" + base.toString(16).uppercase().padStart(2, '0')
            val pids = Elm327ResponseParser.parseSupportedPids(execute(command), base)
            supported += pids
            // El último bit de cada bloque indica si existe el siguiente bloque.
            if ((base + 0x20) !in pids) break
            base += 0x20
        }
        return supported
    }

    suspend fun close() {
        runCatching { transport.close() }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 1_500L
        private const val RESYNC_TIMEOUT_MS = 800L
        private const val MAX_EARLY_STOP_FAILURES = 30
        /** Contestan con información, no con "OK". */
        private val INFO_COMMANDS = listOf("ATI", "ATDP", "ATRV", "AT@1", "ATWS")
        const val RESET_TIMEOUT_MS = 4_000L
        const val PROTOCOL_SEARCH_TIMEOUT_MS = 12_000L
        const val FUNCTIONAL_HEADER = "7DF"
        /** Dirección funcional OBD2 en 29 bits (18 DB 33 F1, con prioridad 18 aparte). */
        const val FUNCTIONAL_HEADER_29 = "DB33F1"
        private const val CLEAR_CODES_COMMAND = "04"
        private const val CLEAR_TIMEOUT_MS = 5_000L
    }
}
