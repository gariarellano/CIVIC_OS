package com.civicos.vehicle.obd

/** Transporte simulado que responde a comandos con texto preconfigurado. */
class FakeElm327Transport(
    private val responses: Map<String, String>,
    private val silentCommands: Set<String> = emptySet(),
) : ObdTransport {
    override val description = "Adaptador de prueba"
    override val kind = TransportKind.BLUETOOTH_CLASSIC
    override var isOpen = false
        private set

    val sent = mutableListOf<String>()
    private var pending = ByteArray(0)

    override suspend fun open() { isOpen = true }
    override suspend fun close() { isOpen = false }

    override suspend fun write(data: ByteArray) {
        val command = String(data, Charsets.US_ASCII).trim()
        sent += command
        if (command in silentCommands) return
        val body = responses[command] ?: "?"
        pending = "$body\r\r>".toByteArray(Charsets.US_ASCII)
    }

    override suspend fun read(buffer: ByteArray): Int {
        if (pending.isEmpty()) {
            kotlinx.coroutines.delay(10)
            return 0
        }
        val n = minOf(buffer.size, pending.size)
        pending.copyInto(buffer, 0, 0, n)
        pending = pending.copyOfRange(n, pending.size)
        return n
    }

    override suspend fun clearInput() { pending = ByteArray(0) }
}
