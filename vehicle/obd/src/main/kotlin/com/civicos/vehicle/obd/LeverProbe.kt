package com.civicos.vehicle.obd

/** Posiciones de la palanca que se prueban con el auto detenido. */
enum class LeverPosition(val label: String) { P("P"), R("R"), N("N"), D("D") }

/** Un byte de un identificador que cambió entre posiciones de la palanca. */
data class LeverByteChange(val did: Int, val index: Int, val values: Map<LeverPosition, Int>) {
    /** true si cada posición capturada tiene un valor distinto: candidato a indicar la marcha. */
    val distinguishesAll: Boolean get() = values.size >= 2 && values.values.toSet().size == values.size
}

/**
 * Compara los bytes capturados en cada posición de la palanca para encontrar
 * cuál cambia con la marcha. No interpreta nada: sólo dice qué byte cambió.
 */
object LeverProbeAnalyzer {
    fun changes(samples: Map<LeverPosition, Map<Int, IntArray>>): List<LeverByteChange> {
        if (samples.size < 2) return emptyList()
        val dids = samples.values.flatMap { it.keys }.toSortedSet()
        val out = mutableListOf<LeverByteChange>()
        for (did in dids) {
            val perPos = samples.mapNotNull { (pos, m) -> m[did]?.let { pos to it } }.toMap()
            if (perPos.size < 2) continue
            val len = perPos.values.minOf { it.size }
            for (i in 0 until len) {
                val values = perPos.mapValues { it.value[i] }
                if (values.values.toSet().size > 1) out += LeverByteChange(did, i, values.toSortedMap(compareBy { it.ordinal }))
            }
        }
        return out.sortedByDescending { it.distinguishesAll }
    }
}
