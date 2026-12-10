package com.civicos.media

import android.service.notification.NotificationListenerService

/**
 * Servicio vacío requerido por Android para leer las sesiones multimedia
 * activas (MediaSessionManager.getActiveSessions). Civic OS no lee ni guarda
 * el contenido de las notificaciones.
 */
class MediaNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        connected = true
    }

    override fun onListenerDisconnected() {
        connected = false
    }

    companion object {
        @Volatile var connected: Boolean = false
            private set
    }
}
