package com.civicos.data

import android.content.Context
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.civicos.vehicle.bluetooth.BluetoothDeviceScanner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

data class SystemStatus(
    val bluetoothOn: Boolean = false,
    val wifiConnected: Boolean = false,
    val gpsEnabled: Boolean = false,
    val nowMs: Long = System.currentTimeMillis(),
)

/** Estado del equipo (no del vehículo): Bluetooth, WiFi, GPS y la hora. */
@Singleton
class SystemStatusMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scanner: BluetoothDeviceScanner,
) {
    val status: Flow<SystemStatus> = flow {
        while (true) {
            emit(read())
            delay(1_000)
        }
    }.distinctUntilChanged()

    private fun read(): SystemStatus {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val wifi = try {
            cm?.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } catch (_: SecurityException) {
            false
        }
        val lm = context.getSystemService(LocationManager::class.java)
        val gps = runCatching { lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true }.getOrDefault(false)
        return SystemStatus(
            bluetoothOn = scanner.isEnabled,
            wifiConnected = wifi,
            gpsEnabled = gps,
            nowMs = System.currentTimeMillis() / 1000 * 1000,
        )
    }
}
