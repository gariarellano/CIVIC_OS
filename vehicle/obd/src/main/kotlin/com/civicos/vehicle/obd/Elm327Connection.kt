package com.civicos.vehicle.obd

import com.civicos.core.model.ClearCodesConfirmation
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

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
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val queue = Mutex()
    private val readBuffer = ByteArray(512)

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
        executeLocked("ATH0", DEFAULT_TIMEOUT_MS)
        executeLocked("ATCRA", DEFAULT_TIMEOUT_MS)
        executeLocked(defaultHeaderCommand, DEFAULT_TIMEOUT_MS)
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
                executeLocked(defaultHeaderCommand, DEFAULT_TIMEOUT_MS)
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
                for (c in restore) executeLocked(c, DEFAULT_TIMEOUT_MS)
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
        val setup = listOf("ATSH$header", "ATCRA$receiveFilter", "ATH1")
        val restore = listOf("ATH0", "ATCRA", defaultHeaderCommand)
        (setup + commands + restore).forEach { ReadOnlyCommandPolicy.requireAllowed(it) }
        return queue.withLock {
            try {
                for (c in setup) {
                    val r = executeLocked(c, DEFAULT_TIMEOUT_MS)
                    if (r !is Elm327Response.Data) return@withLock commands.map { r }
                }
                commands.map { executeLocked(it, timeoutMs) }
            } finally {
                for (c in restore) executeLocked(c, DEFAULT_TIMEOUT_MS)
            }
        }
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

    private suspend fun executeLocked(normalized: String, timeoutMs: Long): Elm327Response {
        val started = clock()
        log.add(ObdLogEntry(started, ObdLogEntry.Direction.TX, normalized))
        return try {
            transport.clearInput()
            transport.write("$normalized\r".toByteArray(Charsets.US_ASCII))
            val raw = withTimeout(timeoutMs) { readUntilPrompt() }
            val elapsed = clock() - started
            log.add(ObdLogEntry(clock(), ObdLogEntry.Direction.RX, raw.trim().replace("\r", " | "), elapsed))
            Elm327ResponseParser.parse(raw, normalized)
        } catch (e: TimeoutCancellationException) {
            log.add(ObdLogEntry(clock(), ObdLogEntry.Direction.ERROR, "Tiempo de espera agotado ($timeoutMs ms) para $normalized"))
            Elm327Response.Timeout(normalized, timeoutMs)
        }
    }

    private suspend fun readUntilPrompt(): String {
        val sb = StringBuilder()
        while (true) {
            val count = transport.read(readBuffer)
            if (count < 0) throw ObdTransportException("El adaptador cerró la conexión")
            if (count == 0) continue
            sb.append(String(readBuffer, 0, count, Charsets.US_ASCII))
            if (sb.contains('>')) return sb.substring(0, sb.indexOf(">"))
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
        val dpn = execute("ATDPN") as? Elm327Response.Data
        protocol = dpn?.lines?.firstOrNull()?.let { Elm327Protocol.fromDpn(it) }
        return protocol
    }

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
        const val RESET_TIMEOUT_MS = 4_000L
        const val PROTOCOL_SEARCH_TIMEOUT_MS = 12_000L
        const val FUNCTIONAL_HEADER = "7DF"
        /** Dirección funcional OBD2 en 29 bits (18 DB 33 F1, con prioridad 18 aparte). */
        const val FUNCTIONAL_HEADER_29 = "DB33F1"
        private const val CLEAR_CODES_COMMAND = "04"
        private const val CLEAR_TIMEOUT_MS = 5_000L
    }
}
