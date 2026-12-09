package com.civicos.vehicle.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.civicos.vehicle.obd.ObdTransport
import com.civicos.vehicle.obd.ObdTransportException
import com.civicos.vehicle.obd.TransportKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * Transporte RFCOMM/SPP para adaptadores ELM327 Bluetooth Classic.
 * La lectura consulta `available()` para no bloquear y permitir que los
 * tiempos de espera de la cola de comandos funcionen.
 */
class BluetoothClassicTransport(
    private val context: Context,
    private val address: String,
    private val name: String?,
) : ObdTransport {

    override val description: String = listOfNotNull(name, address).joinToString(" · ")
    override val kind: TransportKind = TransportKind.BLUETOOTH_CLASSIC

    @Volatile private var socket: BluetoothSocket? = null

    override val isOpen: Boolean get() = socket?.isConnected == true

    @SuppressLint("MissingPermission")
    override suspend fun open(): Unit = withContext(Dispatchers.IO) {
        if (!BluetoothPermissions.canConnect(context)) {
            throw ObdTransportException("Permiso de Bluetooth no concedido")
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: throw ObdTransportException("Este equipo no tiene Bluetooth")
        if (!adapter.isEnabled) throw ObdTransportException("El Bluetooth está apagado")
        runCatching { adapter.cancelDiscovery() }
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            throw ObdTransportException("Dirección Bluetooth inválida: $address", e)
        }
        val secure = device.createRfcommSocketToServiceRecord(SPP_UUID)
        socket = secure
        try {
            secure.connect()
        } catch (first: IOException) {
            runCatching { secure.close() }
            // Algunos clones ELM327 sólo aceptan conexiones no seguras.
            val insecure = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            socket = insecure
            try {
                insecure.connect()
            } catch (second: IOException) {
                runCatching { insecure.close() }
                socket = null
                throw ObdTransportException("No se pudo conectar con el adaptador", second)
            }
        }
    }

    override suspend fun close(): Unit = withContext(Dispatchers.IO) {
        runCatching { socket?.close() }
        socket = null
    }

    override suspend fun write(data: ByteArray): Unit = withContext(Dispatchers.IO) {
        val s = socket ?: throw ObdTransportException("Conexión cerrada")
        try {
            s.outputStream.write(data)
            s.outputStream.flush()
        } catch (e: IOException) {
            throw ObdTransportException("Error al escribir en el adaptador", e)
        }
    }

    override suspend fun read(buffer: ByteArray): Int {
        val s = socket ?: throw ObdTransportException("Conexión cerrada")
        val available = withContext(Dispatchers.IO) {
            try {
                s.inputStream.available()
            } catch (e: IOException) {
                throw ObdTransportException("Se perdió la conexión Bluetooth", e)
            }
        }
        if (available <= 0) {
            delay(POLL_DELAY_MS)
            return 0
        }
        return withContext(Dispatchers.IO) {
            try {
                s.inputStream.read(buffer, 0, minOf(available, buffer.size))
            } catch (e: IOException) {
                throw ObdTransportException("Se perdió la conexión Bluetooth", e)
            }
        }
    }

    override suspend fun clearInput(): Unit = withContext(Dispatchers.IO) {
        val input = socket?.inputStream ?: return@withContext
        try {
            while (input.available() > 0) input.skip(input.available().toLong())
        } catch (_: IOException) {
            // Se reportará en la siguiente lectura.
        }
    }

    companion object {
        /** Serial Port Profile. */
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val POLL_DELAY_MS = 8L
    }
}
