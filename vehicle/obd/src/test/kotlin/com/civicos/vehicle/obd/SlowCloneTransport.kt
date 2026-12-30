package com.civicos.vehicle.obd

import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * Clon ELM327 con sus defectos: tarda, pierde tramas y, como el ELM327 real, abandona lo que está
 * haciendo (STOPPED) si recibe cualquier carácter antes del '>'. Ese carácter se pierde, así que el
 * comando que lo interrumpió le llega sin su primera letra. Con [ignoresWhileBusy] hace lo que otros
 * clones: termina lo suyo y el comando que llegó antes de tiempo se pierde sin respuesta.
 */
class SlowCloneTransport(
    private val clock: () -> Long,
    private val answer: (String, Random) -> String,
    private val latencyMs: (String, Random) -> Long,
    private val ignoresWhileBusy: Boolean = false,
    /** Escribe las tramas al llegar y luego se queda esperando más, como el ELM327. Si es null, todo sale al final. */
    private val firstTextMs: ((String) -> Long?)? = null,
    /** Clon que se traba este tiempo si le llega algo mientras está ocupado. */
    private val hangMs: Long = 20,
    seed: Int = 7,
) : ObdTransport {
    override val description = "Clon lento"
    override val kind = TransportKind.BLUETOOTH_CLASSIC
    override var isOpen = false
        private set

    var interruptions = 0
        private set
    var opened = 0
        private set
    val sent = mutableListOf<String>()
    /** Hora a la que llegó cada comando de [sent]. */
    val sentAt = mutableListOf<Long>()
    private val random = Random(seed)
    private val output = ArrayDeque<Pair<Long, String>>()
    private var busyUntil = 0L

    override suspend fun open() {
        isOpen = true
        opened++
        output.clear()
        busyUntil = 0L
    }

    override suspend fun close() { isOpen = false }

    override suspend fun write(data: ByteArray) {
        var text = String(data, Charsets.US_ASCII)
        val now = clock()
        if (now < busyUntil) {
            interruptions++
            if (ignoresWhileBusy) return
            output.removeAll { it.first > now }
            busyUntil = now + hangMs
            output += busyUntil to "STOPPED\r\r>"
            text = text.drop(1)
        }
        val command = text.trim()
        // Un espacio suelto con el escáner libre no hace nada.
        if ('\r' !in text) return
        sent += command
        sentAt += now
        val start = maxOf(now, busyUntil)
        busyUntil = start + latencyMs(command, random)
        val early = firstTextMs?.invoke(command)
        if (early == null) {
            output += busyUntil to answer(command, random) + "\r\r>"
        } else {
            output += minOf(start + early, busyUntil) to answer(command, random) + "\r"
            output += busyUntil to "\r>"
        }
    }

    override suspend fun read(buffer: ByteArray): Int {
        val next = output.firstOrNull()
        if (next == null || next.first > clock()) {
            delay(8)
            return 0
        }
        output.removeFirst()
        val bytes = next.second.toByteArray(Charsets.US_ASCII)
        bytes.copyInto(buffer)
        return bytes.size
    }

    override suspend fun clearInput() { output.removeAll { it.first <= clock() } }
}
