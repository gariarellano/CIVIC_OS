package com.civicos.vehicle.usb

import android.content.Context
import android.hardware.usb.UsbManager
import com.civicos.vehicle.obd.ObdTransport
import com.civicos.vehicle.obd.ObdTransportException
import com.civicos.vehicle.obd.TransportKind
import com.hoho.android.usbserial.driver.UsbSerialPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Transporte para escáneres ELM327 USB (convertidor USB-serie). Al abrir
 * prueba las velocidades más comunes hasta que el adaptador contesta.
 * Sólo transporta bytes: las reglas de sólo lectura siguen en Elm327Connection.
 */
class UsbSerialTransport(
    private val context: Context,
    private val vendorId: Int,
    private val productId: Int,
    name: String?,
) : ObdTransport {

    override val description: String = name ?: ("Escáner USB " + UsbObdDevices.address(vendorId, productId))
    override val kind: TransportKind = TransportKind.USB

    @Volatile private var port: UsbSerialPort? = null

    override val isOpen: Boolean get() = port?.isOpen == true

    override suspend fun open(): Unit = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(UsbManager::class.java)
            ?: throw ObdTransportException("Este equipo no permite dispositivos USB")
        val driver = UsbObdDevices.findDriver(context, vendorId, productId)
            ?: throw ObdTransportException("No encuentro el escáner USB. Revisa que esté conectado.")
        if (!manager.hasPermission(driver.device)) {
            UsbObdDevices.requestPermission(context, vendorId, productId)
            throw ObdTransportException("Falta permitir el escáner USB: acepta el aviso en pantalla")
        }
        val connection = manager.openDevice(driver.device)
            ?: throw ObdTransportException("No se pudo abrir el escáner USB")
        val p = driver.ports.firstOrNull() ?: run {
            connection.close()
            throw ObdTransportException("El escáner USB no tiene puerto serie")
        }
        try {
            p.open(connection)
        } catch (e: IOException) {
            runCatching { connection.close() }
            throw ObdTransportException("No se pudo abrir el puerto del escáner USB", e)
        }
        runCatching { p.setDTR(true) }
        runCatching { p.setRTS(true) }
        port = p
        if (detectBaudRate(p) == null) {
            runCatching { p.close() }
            port = null
            throw ObdTransportException("El escáner USB no contesta (probé ${BAUD_RATES.joinToString(", ")} baudios)")
        }
    }

    /** Prueba velocidades hasta recibir una respuesta legible con el indicador ">". */
    private fun detectBaudRate(p: UsbSerialPort): Int? {
        val buffer = ByteArray(BUFFER_SIZE)
        for (baud in BAUD_RATES) {
            try {
                p.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                drain(p, buffer)
                // ATI sólo pide la versión del adaptador; no llega al auto.
                p.write("\rATI\r".toByteArray(Charsets.US_ASCII), WRITE_TIMEOUT_MS)
                val text = StringBuilder()
                val deadline = System.currentTimeMillis() + PROBE_WAIT_MS
                while (System.currentTimeMillis() < deadline) {
                    val n = p.read(buffer, READ_TIMEOUT_MS)
                    if (n > 0) text.append(String(buffer, 0, n, Charsets.ISO_8859_1))
                    if (text.contains('>')) break
                }
                if (looksLikeElm(text.toString())) {
                    drain(p, buffer)
                    return baud
                }
            } catch (_: IOException) {
                // Se prueba la siguiente velocidad.
            } catch (_: UnsupportedOperationException) {
                // Algunos chips no permiten cambiar la velocidad: se queda la que tenga.
                return baud
            }
        }
        return null
    }

    private fun looksLikeElm(text: String): Boolean {
        if (text.isEmpty() || !text.contains('>')) return false
        if (text.contains("ELM", ignoreCase = true) || text.contains("OBD", ignoreCase = true)) return true
        val printable = text.count { it == '\r' || it == '\n' || it.code in 0x20..0x7E }
        return printable >= text.length * 0.9
    }

    private fun drain(p: UsbSerialPort, buffer: ByteArray) {
        repeat(20) { if (p.read(buffer, DRAIN_TIMEOUT_MS) <= 0) return }
    }

    override suspend fun close(): Unit = withContext(Dispatchers.IO) {
        runCatching { port?.close() }
        port = null
    }

    override suspend fun write(data: ByteArray): Unit = withContext(Dispatchers.IO) {
        val p = port ?: throw ObdTransportException("Conexión cerrada")
        try {
            p.write(data, WRITE_TIMEOUT_MS)
        } catch (e: IOException) {
            throw ObdTransportException("Se desconectó el escáner USB", e)
        }
    }

    override suspend fun read(buffer: ByteArray): Int {
        val p = port ?: throw ObdTransportException("Conexión cerrada")
        val n = withContext(Dispatchers.IO) {
            try {
                p.read(buffer, READ_TIMEOUT_MS)
            } catch (e: IOException) {
                throw ObdTransportException("Se desconectó el escáner USB", e)
            }
        }
        if (n <= 0) {
            delay(POLL_DELAY_MS)
            return 0
        }
        return n
    }

    override suspend fun clearInput(): Unit = withContext(Dispatchers.IO) {
        val p = port ?: return@withContext
        runCatching { drain(p, ByteArray(BUFFER_SIZE)) }
    }

    companion object {
        /** 38400 es la de casi todos los ELM327 USB; los demás son variantes comunes. */
        val BAUD_RATES = listOf(38_400, 115_200, 9_600, 230_400, 500_000)
        private const val BUFFER_SIZE = 512
        /**
         * Regresa en cuanto llega algo; sólo espera completo si no hay nada. Con esperas cortas Android
         * puede perder bytes que llegan justo cuando se vence, y los bloques Honda tardan en llegar.
         */
        private const val READ_TIMEOUT_MS = 200
        private const val DRAIN_TIMEOUT_MS = 30
        private const val WRITE_TIMEOUT_MS = 1_000
        private const val PROBE_WAIT_MS = 1_500L
        private const val POLL_DELAY_MS = 5L
    }
}
