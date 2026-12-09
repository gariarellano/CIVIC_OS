package com.civicos.core.model

/** Estado de la conexión con la fuente de datos vehiculares. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val target: String, val attempt: Int = 1) : ConnectionState
    data class Initializing(val step: String) : ConnectionState
    data class Connected(val description: String, val protocol: String? = null) : ConnectionState
    data class Reconnecting(val attempt: Int, val nextRetryMs: Long) : ConnectionState
    data class Failed(val reason: String) : ConnectionState

    val isConnected: Boolean get() = this is Connected
}
