package com.civicos.vehicle.obd

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Transporte TCP para escáneres ELM327 WiFi (casi todos usan 192.168.0.10:35000)
 * y para el emulador del Civic que corre en la PC (tools/emulador-civic).
 * Sólo transporta bytes: las reglas de sólo lectura siguen en Elm327Connection.
 */
class WifiTcpTransport(
    val host: String,
    val port: Int,
    name: String? = null,
) : ObdTransport {

    override val description: String = name ?: "WiFi $host:$port"
    override val kind: TransportKind = TransportKind.WIFI

    @Volatile private var socket: Socket? = null
    @Volatile private var input: InputStream? = null
    @Volatile private var output: OutputStream? = null

    override val isOpen: Boolean get() = socket?.let { it.isConnected && !it.isClosed } == true

    override suspend fun open(): Unit = withContext(Dispatchers.IO) {
        val s = Socket()
        try {
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            s.soTimeout = READ_TIMEOUT_MS
        } catch (e: IOException) {
            runCatching { s.close() }
            throw ObdTransportException("No se pudo conectar a $host:$port. Revisa que estés en la misma red WiFi.", e)
        }
        socket = s
        input = s.getInputStream()
        output = s.getOutputStream()
    }

    override suspend fun close(): Unit = withContext(Dispatchers.IO) {
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }

    override suspend fun write(data: ByteArray): Unit = withContext(Dispatchers.IO) {
        val out = output ?: throw ObdTransportException("Conexión cerrada")
        try {
            out.write(data)
            out.flush()
        } catch (e: IOException) {
            throw ObdTransportException("Se perdió la conexión WiFi con el escáner", e)
        }
    }

    override suspend fun read(buffer: ByteArray): Int {
        val inp = input ?: throw ObdTransportException("Conexión cerrada")
        val n = withContext(Dispatchers.IO) {
            try {
                inp.read(buffer)
            } catch (_: SocketTimeoutException) {
                0
            } catch (e: IOException) {
                throw ObdTransportException("Se perdió la conexión WiFi con el escáner", e)
            }
        }
        if (n == 0) delay(POLL_DELAY_MS)
        return n
    }

    override suspend fun clearInput(): Unit = withContext(Dispatchers.IO) {
        val inp = input ?: return@withContext
        runCatching { while (inp.available() > 0) inp.skip(inp.available().toLong()) }
    }

    companion object {
        private const val PREFIX = "tcp:"
        /** Dirección y puerto de casi todos los ELM327 WiFi. */
        const val DEFAULT_HOST = "192.168.0.10"
        const val DEFAULT_PORT = 35_000
        /** Desde el emulador de Android Studio, la PC donde corre el emulador del Civic. */
        const val ANDROID_EMULATOR_HOST = "10.0.2.2"
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 40
        private const val POLL_DELAY_MS = 5L

        /** Se guarda en el mismo campo que la dirección Bluetooth: "tcp:host:puerto". */
        fun address(host: String, port: Int): String = "$PREFIX${host.trim()}:$port"

        fun isTcpAddress(address: String?): Boolean = address?.startsWith(PREFIX) == true

        /** (host, puerto) de una dirección "tcp:host:puerto", o null. */
        fun parse(address: String): Pair<String, Int>? {
            if (!isTcpAddress(address)) return null
            val rest = address.removePrefix(PREFIX)
            val colon = rest.lastIndexOf(':')
            if (colon <= 0) return null
            val host = rest.substring(0, colon).trim()
            val port = rest.substring(colon + 1).toIntOrNull() ?: return null
            if (host.isEmpty() || port !in 1..65_535) return null
            return host to port
        }
    }
}
