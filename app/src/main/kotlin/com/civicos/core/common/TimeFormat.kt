package com.civicos.core.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormat {
    private val locale = Locale.forLanguageTag("es-MX")

    fun time(ms: Long): String = SimpleDateFormat("HH:mm", locale).format(Date(ms))
    fun timeWithSeconds(ms: Long): String = SimpleDateFormat("HH:mm:ss", locale).format(Date(ms))
    fun date(ms: Long): String = SimpleDateFormat("EEE d 'de' MMM", locale).format(Date(ms))
    fun dateTime(ms: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", locale).format(Date(ms))

    /** "hace 3 s", "hace 2 min"... */
    fun relative(fromMs: Long?, nowMs: Long): String {
        if (fromMs == null || fromMs <= 0L) return "N/D"
        val seconds = ((nowMs - fromMs) / 1000).coerceAtLeast(0)
        return when {
            seconds < 60 -> "hace $seconds s"
            seconds < 3600 -> "hace ${seconds / 60} min"
            seconds < 86_400 -> "hace ${seconds / 3600} h"
            else -> dateTime(fromMs)
        }
    }
}
