package com.civicos.vehicle.obd

/**
 * Transporte de bytes hacia un adaptador ELM327. La app implementa
 * Bluetooth Classic (SPP) y USB (adaptadores serie FTDI, CH340, PL2303 y
 * CP210x); WiFi (TCP) también; BLE puede añadirse implementando esta misma interfaz.
 */
interface ObdTransport {
    /** Nombre legible del destino (p. ej. "OBDII 00:1D:A5:68:98:8B"). */
    val description: String
    val kind: TransportKind
    val isOpen: Boolean

    suspend fun open()
    suspend fun close()
    suspend fun write(data: ByteArray)

    /**
     * Lee los bytes disponibles. Debe ser cancelable (no bloquear el hilo de
     * forma indefinida) para que los tiempos de espera funcionen.
     * Devuelve -1 si el flujo se cerró.
     */
    suspend fun read(buffer: ByteArray): Int

    /** Descarta cualquier dato pendiente en el búfer de entrada. */
    suspend fun clearInput()
}

enum class TransportKind(val label: String, val implemented: Boolean) {
    BLUETOOTH_CLASSIC("Bluetooth Classic (SPP)", true),
    BLUETOOTH_LE("Bluetooth LE", false),
    USB("USB", true),
    WIFI("WiFi (TCP)", true),
}

class ObdTransportException(message: String, cause: Throwable? = null) : Exception(message, cause)
