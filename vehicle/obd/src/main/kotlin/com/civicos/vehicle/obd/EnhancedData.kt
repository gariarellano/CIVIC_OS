package com.civicos.vehicle.obd

/** ECU a la que se dirige una consulta de datos propios del fabricante. */
enum class EcuTarget(val label: String, val header: String?) {
    /** Dirección funcional 7DF: responde la ECU que tenga el dato. */
    BROADCAST("Todas las ECU (7DF)", null),
    /** Módulo del motor y la transmisión (PCM) por dirección física. */
    PCM("Motor y transmisión (7E0)", "7E0"),
}

/**
 * Dato propio de Honda (servicio 0x22) que se ha reportado en foros o en
 * apps como Torque. Ninguno está confirmado en el Civic 2013 hasta probarlo.
 */
data class EnhancedPid(
    val id: String,
    val label: String,
    val did: Int,
    val unit: String,
    val formula: String,
    val sourceNote: String,
    val decode: (IntArray) -> Double?,
) {
    val command: String get() = "22" + did.toString(16).uppercase().padStart(4, '0')
}

object HondaEnhancedCatalog {
    val ATF_TEMP = EnhancedPid(
        id = "atf_temp",
        label = "Temperatura del aceite de la transmisión (ATF)",
        did = 0x2201,
        unit = "°C",
        formula = "byte 26 - 40",
        sourceNote = "Visto en tu Civic 2013 (subió de 30 a 54 °C). Falta compararlo con otro medidor.",
        decode = { data -> data.getOrNull(26)?.let { it - 40.0 } },
    )

    val candidates: List<EnhancedPid> = listOf(ATF_TEMP)
}

/** Resultado de leer un identificador con el servicio 0x22. */
sealed interface EnhancedReadResult {
    /** La ECU respondió con datos. [data] son los bytes tras el identificador. */
    data class Value(val did: Int, val data: IntArray) : EnhancedReadResult {
        val hex: String get() = data.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') }
        override fun equals(other: Any?) = other is Value && other.did == did && other.data.contentEquals(data)
        override fun hashCode() = 31 * did + data.contentHashCode()
    }

    /** Respuesta negativa UDS (7F 22 NRC). */
    data class Negative(val code: Int) : EnhancedReadResult {
        val description: String get() = when (code) {
            0x11 -> "Servicio no soportado por la ECU"
            0x12 -> "Subfunción no soportada"
            0x13 -> "Longitud de mensaje incorrecta"
            0x22 -> "Condiciones no correctas"
            0x31 -> "Identificador no soportado"
            0x33 -> "Acceso restringido (seguridad)"
            0x78 -> "La ECU pidió más tiempo"
            else -> "Respuesta negativa 0x" + code.toString(16).uppercase().padStart(2, '0')
        }
    }

    /**
     * La ECU empezó a responder un mensaje largo pero sólo llegó una parte
     * (pasa con algunos adaptadores al preguntar a todas las ECU). [data] son
     * los bytes recibidos en orden tras el identificador; de [partial] sí se pueden leer las señales
     * cuyas partes llegaron.
     */
    data class Incomplete(
        val did: Int, val data: IntArray, val received: Int, val expected: Int,
        /** Lo que llegó, cada byte en su lugar, si el escáner entregó las tramas con su número. */
        val partial: IsoTpFrames.SparseMessage? = null,
    ) : EnhancedReadResult {
        val hex: String get() = data.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') }
        override fun equals(other: Any?) = other is Incomplete && other.did == did && other.data.contentEquals(data) &&
            other.received == received && other.expected == expected
        override fun hashCode() = 31 * did + data.contentHashCode()
    }

    data object NoResponse : EnhancedReadResult
    data class Failure(val message: String) : EnhancedReadResult
}

object EnhancedResponseParser {
    private const val POSITIVE_RESPONSE = 0x62
    private const val NEGATIVE_RESPONSE = 0x7F
    private const val SERVICE = 0x22

    fun parse(response: Elm327Response, did: Int): EnhancedReadResult = when (response) {
        Elm327Response.NoData -> EnhancedReadResult.NoResponse
        is Elm327Response.Timeout -> EnhancedReadResult.NoResponse
        is Elm327Response.Error -> EnhancedReadResult.Failure(response.type.description)
        is Elm327Response.Data -> parseLines(response.lines, did)
    }

    private fun parseLines(lines: List<String>, did: Int): EnhancedReadResult {
        val hi0 = (did shr 8) and 0xFF
        val lo0 = did and 0xFF
        // Tramas con encabezado (ATH1): se arma el ISO-TP con el largo real.
        IsoTpFrames.assemble(lines)?.let { a ->
            val b = a.bytes
            if (b.size >= 3 && b[0] == NEGATIVE_RESPONSE && b[1] == SERVICE) return EnhancedReadResult.Negative(b[2])
            if (b.size >= 3 && b[0] == POSITIVE_RESPONSE && b[1] == hi0 && b[2] == lo0) {
                val data = b.copyOfRange(3, b.size)
                return if (a.complete) {
                    if (data.isEmpty()) EnhancedReadResult.Failure("Respuesta sin datos") else EnhancedReadResult.Value(did, data)
                } else {
                    val partial = IsoTpFrames.assembleSparse(lines, sender = "0E")
                    EnhancedReadResult.Incomplete(did, data, partial?.received ?: b.size, a.expected, partial)
                }
            }
            if (a.expected > 0 && b.isEmpty() && a.missingFrames.isNotEmpty()) {
                return EnhancedReadResult.Failure("Respuesta incompleta: faltan tramas ${a.missingFrames.joinToString()}")
            }
        }
        val messages = buildList {
            Elm327ResponseParser.assembleMultiFrame(lines)?.let { add(it) }
            lines.mapNotNullTo(this) { Elm327ResponseParser.hexToBytes(it) }
        }
        val hi = (did shr 8) and 0xFF
        val lo = did and 0xFF
        for (bytes in messages) {
            for (i in 0 until bytes.size - 2) {
                if (bytes[i] == POSITIVE_RESPONSE && bytes[i + 1] == hi && bytes[i + 2] == lo) {
                    val data = bytes.copyOfRange(i + 3, bytes.size)
                    return if (data.isEmpty()) EnhancedReadResult.Failure("Respuesta sin datos") else EnhancedReadResult.Value(did, data)
                }
                if (bytes[i] == NEGATIVE_RESPONSE && bytes[i + 1] == SERVICE) {
                    return EnhancedReadResult.Negative(bytes[i + 2])
                }
            }
        }
        Elm327ResponseParser.assemblePartialMultiFrame(lines)?.let { (bytes, expected) ->
            if (bytes.size >= 3 && bytes[0] == POSITIVE_RESPONSE && bytes[1] == hi && bytes[2] == lo) {
                return EnhancedReadResult.Incomplete(did, bytes.copyOfRange(3, bytes.size), bytes.size, expected)
            }
        }
        return EnhancedReadResult.Failure("Respuesta no reconocida: " + lines.joinToString(" "))
    }
}
