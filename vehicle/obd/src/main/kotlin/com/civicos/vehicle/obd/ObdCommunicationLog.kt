package com.civicos.vehicle.obd

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Registro en memoria (búfer circular) de la comunicación con el adaptador. */
class ObdCommunicationLog(private val capacity: Int = 300) {
    private val _entries = MutableStateFlow<List<ObdLogEntry>>(emptyList())
    val entries: StateFlow<List<ObdLogEntry>> = _entries

    fun add(entry: ObdLogEntry) {
        _entries.update { (it + entry).takeLast(capacity) }
    }

    fun clear() {
        _entries.value = emptyList()
    }
}

data class ObdLogEntry(
    val timestampMs: Long,
    val direction: Direction,
    val text: String,
    val durationMs: Long? = null,
) {
    enum class Direction(val symbol: String) { TX("→"), RX("←"), INFO("•"), ERROR("✕") }
}
