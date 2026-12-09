package com.civicos.vehicle.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

data class BluetoothDeviceInfo(
    val name: String?,
    val address: String,
    val bonded: Boolean,
) {
    /** Heurística para resaltar adaptadores típicos; no garantiza compatibilidad. */
    val looksLikeObdAdapter: Boolean
        get() = name?.uppercase()?.let { n ->
            listOf("OBD", "ELM", "V-LINK", "VLINK", "VEEPEAK", "KONNWEI", "VGATE", "ICAR").any { n.contains(it) }
        } ?: false
}

@Singleton
class BluetoothDeviceScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val adapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    val isSupported: Boolean get() = adapter != null

    val isEnabled: Boolean
        get() = try {
            adapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }

    @SuppressLint("MissingPermission")
    fun bondedDevices(): List<BluetoothDeviceInfo> {
        if (!BluetoothPermissions.canConnect(context)) return emptyList()
        return try {
            adapter?.bondedDevices.orEmpty().map { BluetoothDeviceInfo(it.name, it.address, bonded = true) }
                .sortedByDescending { it.looksLikeObdAdapter }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /** Descubrimiento de dispositivos cercanos (~12 s). Termina al cerrar el colector. */
    @SuppressLint("MissingPermission")
    fun discover(): Flow<BluetoothDeviceInfo> = callbackFlow {
        val bt = adapter
        if (bt == null || !BluetoothPermissions.hasAll(context)) {
            close()
            return@callbackFlow
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = IntentCompat.getParcelableExtra(
                            intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java,
                        ) ?: return
                        val name = try { device.name } catch (_: SecurityException) { null }
                        val bonded = try {
                            device.bondState == BluetoothDevice.BOND_BONDED
                        } catch (_: SecurityException) {
                            false
                        }
                        trySend(BluetoothDeviceInfo(name, device.address, bonded))
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> close()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        try {
            if (bt.isDiscovering) bt.cancelDiscovery()
            if (!bt.startDiscovery()) close()
        } catch (e: SecurityException) {
            close(e)
        }
        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
            runCatching { bt.cancelDiscovery() }
        }
    }
}
