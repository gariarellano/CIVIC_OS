package com.civicos.vehicle.obd

/**
 * Arma un mensaje ISO-TP a partir de tramas CAN con encabezado (ATH1), como
 * "18DAF10E1039622660801FFF". Así se ve el largo real que anuncia la ECU y qué
 * tramas faltan si el escáner pierde alguna.
 */
object IsoTpFrames {
    data class Assembly(
        /** Bytes del mensaje (sin el PCI), en orden. */
        val bytes: IntArray,
        /** Largo anunciado por la ECU. */
        val expected: Int,
        /** Números de trama consecutiva (1, 2, …) que no llegaron. */
        val missingFrames: List<Int>,
    ) {
        val complete: Boolean get() = bytes.size >= expected && missingFrames.isEmpty()
    }

    private val line29 = Regex("^18DAF1([0-9A-F]{2})([0-9A-F]+)$")
    private val line11 = Regex("^(7E[89A-F])([0-9A-F]+)$")

    /** Devuelve null si las líneas no parecen tramas con encabezado. */
    fun assemble(lines: List<String>): Assembly? {
        val frames = lines.mapNotNull { raw ->
            val compact = raw.replace(" ", "").uppercase()
            val m = line29.matchEntire(compact) ?: line11.matchEntire(compact) ?: return@mapNotNull null
            Elm327ResponseParser.hexToBytes(m.groupValues[2])
        }
        if (frames.isEmpty()) return null
        val first = frames.first()
        if (first.isEmpty()) return null
        return when (first[0] shr 4) {
            0x0 -> {
                val len = first[0] and 0x0F
                val data = first.copyOfRange(1, minOf(first.size, 1 + len))
                Assembly(data, len, emptyList())
            }
            0x1 -> {
                if (first.size < 2) return null
                val expected = ((first[0] and 0x0F) shl 8) or first[1]
                val out = ArrayList<Int>(expected)
                first.drop(2).forEach { out += it }
                val missing = mutableListOf<Int>()
                var nextSeq = 1 // número de trama esperado (1, 2, …), sin dar la vuelta
                for (frame in frames.drop(1)) {
                    if (frame.isEmpty() || frame[0] shr 4 != 0x2) continue
                    val sn = frame[0] and 0x0F
                    // Avanza hasta la trama que llegó; las que se saltó faltan.
                    while ((nextSeq and 0x0F) != sn && missing.size < 64) {
                        missing += nextSeq
                        repeat(7) { out += -1 }
                        nextSeq++
                    }
                    frame.drop(1).forEach { out += it }
                    nextSeq++
                }
                // Tramas que nunca llegaron al final.
                val totalFrames = if (expected <= 6) 0 else (expected - 6 + 6) / 7
                while (nextSeq <= totalFrames) { missing += nextSeq; nextSeq++ }
                val trimmed = out.take(expected)
                if (missing.isEmpty()) {
                    Assembly(trimmed.toIntArray(), expected, emptyList())
                } else {
                    // Sólo lo que llegó en orden antes del primer hueco es confiable.
                    val firstGap = trimmed.indexOf(-1).let { if (it < 0) trimmed.size else it }
                    Assembly(trimmed.take(firstGap).toIntArray(), expected, missing)
                }
            }
            else -> null
        }
    }
}
