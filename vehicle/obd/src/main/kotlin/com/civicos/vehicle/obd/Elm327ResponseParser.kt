package com.civicos.vehicle.obd

import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DtcKind

/**
 * Procesamiento puro (sin E/S) de las respuestas de texto del ELM327.
 * Todo lo que no se puede interpretar con certeza se descarta: nunca se
 * inventan valores.
 */
object Elm327ResponseParser {

    private val noiseLinePrefixes = listOf("SEARCHING", "BUS INIT")
    private val hexLine = Regex("^[0-9A-F]+$")
    private val frameIndexPrefix = Regex("^([0-9A-F]):")
    /** Trama CAN de 29 bits con encabezado (ATH1). */
    private val headerFrame = Regex("^18 ?DA ?F1( ?[0-9A-F]{2}){2,9}$")
    private val voltagePattern = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*V")

    /**
     * Convierte el texto crudo recibido (hasta el prompt '>') en una respuesta
     * tipificada. [command] se usa para eliminar el eco si está activado.
     */
    fun parse(raw: String, command: String): Elm327Response {
        val lines = cleanLines(raw, command)
        if (lines.isEmpty()) return Elm327Response.NoData
        // El clon puede entregar tramas buenas y terminar con un aviso ("BUFFER FULL", "NO DATA"...). Lo que
        // llegó sirve: cada trama trae su número y quien la lee sabe cuáles faltan.
        if (lines.any(headerFrame::matches)) return Elm327Response.Data(lines)
        val joined = lines.joinToString(" ")
        if (lines.any { it.replace(" ", "") == "NODATA" }) return Elm327Response.NoData
        detectError(lines)?.let { return Elm327Response.Error(it, joined) }
        return Elm327Response.Data(lines)
    }

    fun cleanLines(raw: String, command: String? = null): List<String> {
        val normalizedCommand = command?.uppercase()?.replace(" ", "")
        return raw.replace(">", "")
            .split('\r', '\n')
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .filterNot { line -> noiseLinePrefixes.any { line.startsWith(it) } }
            .filterNot { line -> normalizedCommand != null && line.replace(" ", "") == normalizedCommand }
            .map { line ->
                // "SEARCHING..." puede venir pegado a la respuesta en algunos clones.
                line.removePrefix("SEARCHING...").trim()
            }
            .filter { it.isNotEmpty() }
    }

    private fun detectError(lines: List<String>): Elm327ErrorType? {
        for (line in lines) {
            if (line == "?") return Elm327ErrorType.UNKNOWN_COMMAND
            val compact = line.replace(" ", "")
            if (hexLine.matches(compact) || frameIndexPrefix.containsMatchIn(compact)) continue
            Elm327ErrorType.entries
                .filter { it != Elm327ErrorType.UNKNOWN_COMMAND && it != Elm327ErrorType.GENERIC_ERROR }
                .firstOrNull { compact.contains(it.token.replace(" ", "")) }
                ?.let { return it }
            if (compact.contains("ERROR")) return Elm327ErrorType.GENERIC_ERROR
        }
        return null
    }

    /** Convierte una línea hexadecimal ("41 0C 1A F8" o "410C1AF8") en bytes. */
    fun hexToBytes(line: String): IntArray? {
        val compact = line.replace(" ", "").uppercase()
        if (compact.isEmpty() || compact.length % 2 != 0 || !hexLine.matches(compact)) return null
        return IntArray(compact.length / 2) { i -> compact.substring(i * 2, i * 2 + 2).toInt(16) }
    }

    /**
     * Extrae los bytes de datos para una respuesta del modo 01 (0x41).
     * Si varias ECU responden se toma la primera respuesta válida.
     */
    fun extractMode01Data(lines: List<String>, pid: Int, expectedBytes: Int): IntArray? {
        for (line in lines) {
            val bytes = hexToBytes(line) ?: continue
            for (i in 0 until bytes.size - 1) {
                if (bytes[i] == 0x41 && bytes[i + 1] == pid) {
                    val start = i + 2
                    if (bytes.size - start >= expectedBytes) {
                        return bytes.copyOfRange(start, start + expectedBytes)
                    }
                }
            }
        }
        return null
    }

    /**
     * Extrae los datos de una respuesta del modo 02 (0x42 PID FRAME datos).
     */
    fun extractMode02Data(lines: List<String>, pid: Int, frame: Int, expectedBytes: Int): IntArray? {
        for (line in lines) {
            val bytes = hexToBytes(line) ?: continue
            for (i in 0 until bytes.size - 2) {
                if (bytes[i] == 0x42 && bytes[i + 1] == pid && bytes[i + 2] == frame) {
                    val start = i + 3
                    if (bytes.size - start >= expectedBytes) return bytes.copyOfRange(start, start + expectedBytes)
                }
            }
        }
        return null
    }

    /** Valor de un PID estándar dentro de la foto de la falla (freeze frame). */
    fun decodeFreezeFramePid(response: Elm327Response, definition: StandardPid, frame: Int = 0): Double? {
        val lines = (response as? Elm327Response.Data)?.lines ?: return null
        val data = extractMode02Data(lines, definition.pidNumber, frame, definition.dataBytes) ?: return null
        return definition.decode(data)
    }

    /** Código que provocó la foto de la falla (PID 02 del modo 02). Null si es 00 00. */
    fun parseFreezeFrameDtc(response: Elm327Response, frame: Int = 0): String? {
        val lines = (response as? Elm327Response.Data)?.lines ?: return null
        val data = extractMode02Data(lines, 0x02, frame, 2) ?: return null
        return decodeDtc(data[0], data[1])
    }

    /** Respuesta positiva al borrado de códigos (0x44). */
    fun isClearCodesAccepted(response: Elm327Response): Boolean {
        val lines = (response as? Elm327Response.Data)?.lines ?: return false
        return lines.any { line -> hexToBytes(line)?.firstOrNull() == 0x44 }
    }

    fun decodePid(response: Elm327Response, definition: StandardPid): Double? {
        val lines = (response as? Elm327Response.Data)?.lines ?: return null
        val data = extractMode01Data(lines, definition.pidNumber, definition.dataBytes) ?: return null
        return definition.decode(data)
    }

    /**
     * Junta datos comunes para pedirlos en una sola consulta. Cada grupo cabe en una trama (7 bytes con el
     * 41), así nunca depende de las tramas que el escáner pierde.
     */
    fun groupPids(pids: List<StandardPid>): List<List<StandardPid>> {
        val groups = mutableListOf<MutableList<StandardPid>>()
        for (pid in pids) {
            val fits = groups.firstOrNull { g -> g.sumOf { 1 + it.dataBytes } + 1 + pid.dataBytes <= 6 }
            if (fits != null) fits += pid else groups += mutableListOf(pid)
        }
        return groups
    }

    /**
     * Respuesta a varios datos en una consulta ("410C0BB80D3C"). Sólo vale si trae exactamente lo que se
     * pidió: con un byte de más o de menos no se sabe qué es cada cosa y se descarta completa.
     */
    fun decodeGroup(response: Elm327Response, pids: List<StandardPid>): Map<StandardPid, Double> {
        if (pids.size == 1) return decodePid(response, pids[0])?.let { mapOf(pids[0] to it) }.orEmpty()
        for (line in (response as? Elm327Response.Data)?.lines.orEmpty()) {
            val bytes = hexToBytes(line) ?: continue
            if (bytes[0] != 0x41 || bytes.size != 1 + pids.sumOf { 1 + it.dataBytes }) continue
            val values = mutableMapOf<StandardPid, Double>()
            var i = 1
            while (i < bytes.size) {
                val pid = pids.firstOrNull { it.pidNumber == bytes[i] && it !in values } ?: break
                if (i + pid.dataBytes >= bytes.size) break
                values[pid] = pid.decode(bytes.copyOfRange(i + 1, i + 1 + pid.dataBytes)) ?: break
                i += 1 + pid.dataBytes
            }
            if (values.size == pids.size) return values
        }
        return emptyMap()
    }

    /**
     * Decodifica las respuestas de "PIDs soportados" (0100, 0120, 0140...).
     * Devuelve el conjunto de PIDs (números) que la ECU declara soportar.
     */
    fun parseSupportedPids(response: Elm327Response, basePid: Int): Set<Int> {
        val lines = (response as? Elm327Response.Data)?.lines ?: return emptySet()
        val result = mutableSetOf<Int>()
        // Varias ECU pueden responder: se combinan sus capacidades.
        for (line in lines) {
            val data = extractMode01Data(listOf(line), basePid, 4) ?: continue
            val mask = (data[0].toLong() shl 24) or (data[1].toLong() shl 16) or
                (data[2].toLong() shl 8) or data[3].toLong()
            for (bit in 0 until 32) {
                if (mask and (1L shl (31 - bit)) != 0L) result += basePid + bit + 1
            }
        }
        return result
    }

    /** Monitor status (PID 0101): MIL encendida y número de DTC confirmados. */
    fun parseMonitorStatus(response: Elm327Response): MonitorStatus? {
        val lines = (response as? Elm327Response.Data)?.lines ?: return null
        val data = extractMode01Data(lines, 0x01, 4) ?: return null
        return MonitorStatus(milOn = data[0] and 0x80 != 0, dtcCount = data[0] and 0x7F)
    }

    /** Voltaje reportado por el comando ATRV (p. ej. "12.6V"). */
    fun parseAdapterVoltage(response: Elm327Response): Double? {
        val lines = (response as? Elm327Response.Data)?.lines ?: return null
        return lines.firstNotNullOfOrNull { voltagePattern.find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
    }

    /**
     * Ensambla una respuesta multitrama ISO 15765 (CAN) con encabezados
     * desactivados:
     * ```
     * 00E
     * 0: 43 06 01 33 01 34
     * 1: 01 35 01 36 01 37
     * 2: 01 38 00 00 00 00
     * ```
     * Devuelve los bytes del mensaje o null si las líneas no siguen ese formato.
     */
    /**
     * Como [assembleMultiFrame] pero acepta respuestas cortadas: devuelve los
     * bytes que sí llegaron y la longitud que anunció la ECU.
     */
    fun assemblePartialMultiFrame(lines: List<String>): Pair<IntArray, Int>? {
        if (lines.size < 2) return null
        val header = lines.first().replace(" ", "")
        if (header.length != 3 || !hexLine.matches(header)) return null
        val totalLength = header.toInt(16)
        val frames = lines.drop(1).mapNotNull { line ->
            val compact = line.replace(" ", "")
            val match = frameIndexPrefix.find(compact) ?: return@mapNotNull null
            val payload = hexToBytes(compact.substring(match.value.length)) ?: return@mapNotNull null
            match.groupValues[1].toInt(16) to payload
        }
        if (frames.isEmpty()) return null
        val ordered = frames.sortedBy { it.first }.flatMap { it.second.toList() }
        return ordered.take(totalLength).toIntArray() to totalLength
    }

    fun assembleMultiFrame(lines: List<String>): IntArray? {
        if (lines.size < 2) return null
        val header = lines.first().replace(" ", "")
        if (header.length != 3 || !hexLine.matches(header)) return null
        val totalLength = header.toInt(16)
        val frames = lines.drop(1).mapNotNull { line ->
            val compact = line.replace(" ", "")
            val match = frameIndexPrefix.find(compact) ?: return@mapNotNull null
            val index = match.groupValues[1].toInt(16)
            val payload = hexToBytes(compact.substring(match.value.length)) ?: return@mapNotNull null
            index to payload
        }
        if (frames.isEmpty()) return null
        val ordered = frames.sortedBy { it.first }.flatMap { it.second.toList() }
        if (ordered.size < totalLength) return null
        return ordered.take(totalLength).toIntArray()
    }

    /**
     * Decodifica la respuesta de los modos 03 / 07 / 0A.
     *
     * @param isCan si el protocolo activo es CAN (ISO 15765), el primer byte
     * tras el encabezado es el número de códigos. En protocolos antiguos cada
     * línea contiene exactamente tres códigos (rellenados con 00 00).
     */
    fun parseTroubleCodes(response: Elm327Response, kind: DtcKind, isCan: Boolean): List<DiagnosticTroubleCode> {
        val lines = (response as? Elm327Response.Data)?.lines ?: return emptyList()
        val responseHeader = kind.obdMode.toInt(16) + 0x40
        val messages: List<IntArray> = assembleMultiFrame(lines)?.let { listOf(it) }
            ?: lines.mapNotNull { hexToBytes(it) }

        val codes = linkedSetOf<String>()
        for (message in messages) {
            val headerIndex = message.indexOf(responseHeader)
            if (headerIndex < 0) continue
            var payload = message.copyOfRange(headerIndex + 1, message.size)
            if (isCan) {
                if (payload.isEmpty()) continue
                val count = payload[0]
                payload = payload.copyOfRange(1, payload.size)
                val usable = minOf(count * 2, payload.size - payload.size % 2)
                payload = payload.copyOfRange(0, usable)
            }
            var i = 0
            while (i + 1 < payload.size) {
                decodeDtc(payload[i], payload[i + 1])?.let { codes += it }
                i += 2
            }
        }
        return codes.map { DiagnosticTroubleCode(it, kind) }
    }

    /** Convierte dos bytes en un código "P0133". Devuelve null para 00 00 (relleno). */
    fun decodeDtc(a: Int, b: Int): String? {
        if (a == 0 && b == 0) return null
        val system = when ((a shr 6) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val digit2 = (a shr 4) and 0x03
        val digit3 = a and 0x0F
        return buildString {
            append(system)
            append(digit2)
            append(digit3.toString(16).uppercase())
            append(b.toString(16).uppercase().padStart(2, '0'))
        }
    }
}

data class MonitorStatus(val milOn: Boolean, val dtcCount: Int)
