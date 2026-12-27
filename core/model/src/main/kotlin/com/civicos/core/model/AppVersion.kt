package com.civicos.core.model

/** Versión de la app («0.13.0», con o sin «v»). Se compara por números: 0.10 es mayor que 0.9. */
data class AppVersion(val parts: List<Int>) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int {
        for (i in 0 until maxOf(parts.size, other.parts.size)) {
            val d = parts.getOrElse(i) { 0 }.compareTo(other.parts.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    override fun toString() = parts.joinToString(".")

    companion object {
        /** null si no es una versión normal: una de prueba («1.0-beta») no se ofrece. */
        fun parse(text: String): AppVersion? {
            val clean = text.trim().removePrefix("v")
            if (!clean.matches(Regex("\\d{1,6}(\\.\\d{1,6}){1,3}"))) return null
            return AppVersion(clean.split('.').map(String::toInt))
        }
    }
}
