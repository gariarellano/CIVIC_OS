package com.civicos.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** Posiciones del GPS del estéreo, sin servicios de Google. Sólo escucha mientras alguien las usa. */
class LocationSource @Inject constructor(@ApplicationContext private val context: Context) {

    /** Hay que tener ya el permiso de ubicación. */
    @SuppressLint("MissingPermission")
    fun updates(): Flow<Location> = callbackFlow {
        val manager = context.getSystemService(LocationManager::class.java)
        var lastGpsNanos = 0L
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (location.provider == LocationManager.GPS_PROVIDER) {
                    lastGpsNanos = location.elapsedRealtimeNanos
                } else if (location.elapsedRealtimeNanos - lastGpsNanos < GPS_PRIORITY_NANOS) {
                    // La posición por red es muy imprecisa: sólo suple al GPS cuando falta.
                    return
                }
                trySend(location)
            }

            // En Android 8 y 9 estos métodos no traen implementación propia.
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
            @Deprecated("Sólo lo llaman versiones viejas de Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
            // Un estéreo puede no tener alguno de los dos, o dar sólo ubicación aproximada.
            runCatching { manager.requestLocationUpdates(provider, 1_000L, 0f, listener, Looper.getMainLooper()) }
        }
        awaitClose { manager.removeUpdates(listener) }
    }.conflate()

    private companion object {
        const val GPS_PRIORITY_NANOS = 15_000_000_000L
    }
}
