package com.civicos.vehicle.usb

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import com.hoho.android.usbserial.driver.FtdiSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialProber

/** Escáner OBD2 USB conectado al estéreo. */
data class UsbObdDevice(
    val vendorId: Int,
    val productId: Int,
    /** Chip del cable (FTDI, CH34x, PL2303, CP21xx…). */
    val chip: String,
    val productName: String?,
    val hasPermission: Boolean,
) {
    val address: String get() = UsbObdDevices.address(vendorId, productId)
    val label: String get() = "Escáner USB " + (productName?.takeIf { it.isNotBlank() } ?: chip)
}

/**
 * Busca adaptadores ELM327 USB (convertidores USB-serie) y guarda su
 * identificación como "usb:VVVV:PPPP" en el mismo campo que la dirección
 * Bluetooth del adaptador.
 */
object UsbObdDevices {
    private const val FTDI_VENDOR_ID = 0x0403
    private const val PREFIX = "usb:"
    const val ACTION_USB_PERMISSION = "com.civicos.app.USB_PERMISSION"

    fun address(vendorId: Int, productId: Int): String = PREFIX + "%04X:%04X".format(vendorId, productId)

    fun isUsbAddress(address: String?): Boolean = address?.startsWith(PREFIX) == true

    /** (vendorId, productId) de una dirección "usb:VVVV:PPPP", o null. */
    fun parse(address: String): Pair<Int, Int>? {
        if (!isUsbAddress(address)) return null
        val parts = address.removePrefix(PREFIX).split(':')
        if (parts.size != 2) return null
        val vid = parts[0].toIntOrNull(16) ?: return null
        val pid = parts[1].toIntOrNull(16) ?: return null
        return vid to pid
    }

    fun drivers(context: Context): List<UsbSerialDriver> {
        val manager = context.getSystemService(UsbManager::class.java) ?: return emptyList()
        return runCatching { manager.deviceList.values.mapNotNull(::driverFor) }.getOrDefault(emptyList())
    }

    /** Los chips FTDI funcionan igual aunque la marca del escáner les haya puesto otro número de producto. */
    private fun driverFor(device: UsbDevice): UsbSerialDriver? =
        UsbSerialProber.getDefaultProber().probeDevice(device)
            ?: if (device.vendorId == FTDI_VENDOR_ID) FtdiSerialDriver(device) else null

    fun findDriver(context: Context, vendorId: Int, productId: Int): UsbSerialDriver? =
        drivers(context).firstOrNull { it.device.vendorId == vendorId && it.device.productId == productId }

    fun list(context: Context): List<UsbObdDevice> {
        val manager = context.getSystemService(UsbManager::class.java) ?: return emptyList()
        return drivers(context).map { describe(manager, it) }
    }

    /** El dispositivo es un convertidor USB-serie que sabemos manejar. */
    fun describe(context: Context, device: UsbDevice): UsbObdDevice? {
        val manager = context.getSystemService(UsbManager::class.java) ?: return null
        val driver = driverFor(device) ?: return null
        return describe(manager, driver)
    }

    private fun describe(manager: UsbManager, driver: UsbSerialDriver): UsbObdDevice {
        val d = driver.device
        return UsbObdDevice(
            vendorId = d.vendorId,
            productId = d.productId,
            chip = driver.javaClass.simpleName.removeSuffix("SerialDriver").ifBlank { "USB-serie" },
            productName = runCatching { d.productName }.getOrNull(),
            hasPermission = manager.hasPermission(d),
        )
    }

    /** Muestra el aviso de Android para permitir que Civic OS use el escáner. */
    fun requestPermission(context: Context, vendorId: Int, productId: Int): Boolean {
        val manager = context.getSystemService(UsbManager::class.java) ?: return false
        val driver = findDriver(context, vendorId, productId) ?: return false
        if (manager.hasPermission(driver.device)) return true
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        manager.requestPermission(driver.device, PendingIntent.getBroadcast(context, 0, intent, flags))
        return false
    }
}
