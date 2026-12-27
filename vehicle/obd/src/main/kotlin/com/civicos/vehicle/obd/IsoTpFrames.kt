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

    /**
     * Mensaje al que le pueden faltar tramas. Cada byte está en su lugar real,
     * calculado con el número de trama; los que no llegaron son null.
     */
    class SparseMessage(val expected: Int, private val bytes: Array<Int?>) {
        fun byteAt(index: Int): Int? = bytes.getOrNull(index)
        val complete: Boolean get() = bytes.all { it != null }
        val received: Int get() = bytes.count { it != null }
    }

    /**
     * Arma la respuesta de una sola ECU ([sender], p. ej. "0E") aunque el
     * escáner haya perdido tramas. Exige la primera trama (trae el largo) y
     * números de trama siempre crecientes; si algo no cuadra devuelve null.
     */
    fun assembleSparse(lines: List<String>, sender: String): SparseMessage? {
        val frames = lines.mapNotNull { raw ->
            val m = line29.matchEntire(raw.replace(" ", "").uppercase()) ?: return@mapNotNull null
            if (m.groupValues[1] != sender) null else Elm327ResponseParser.hexToBytes(m.groupValues[2])
        }
        val first = frames.firstOrNull() ?: return null
        when (first[0] shr 4) {
            0x0 -> {
                val length = first[0] and 0x0F
                if (length == 0 || frames.size != 1) return null
                return SparseMessage(length, Array(length) { first.getOrNull(it + 1) })
            }
            0x1 -> {
                if (first.size < 8) return null
                val length = ((first[0] and 0x0F) shl 8) or first[1]
                // Con más de 15 tramas el número se repite y ya no se sabe cuál es cuál.
                if (length <= 7 || length > 6 + 15 * 7) return null
                val out = arrayOfNulls<Int>(length)
                for (i in 0 until 6) out[i] = first[i + 2]
                var last = 0
                for (frame in frames.drop(1)) {
                    val sequence = frame[0] and 0x0F
                    if (frame[0] shr 4 != 0x2 || sequence <= last) return null
                    last = sequence
                    for (i in 1 until frame.size) {
                        val position = 6 + (sequence - 1) * 7 + (i - 1)
                        if (position < length) out[position] = frame[i]
                    }
                }
                return SparseMessage(length, out)
            }
            else -> return null
        }
    }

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
