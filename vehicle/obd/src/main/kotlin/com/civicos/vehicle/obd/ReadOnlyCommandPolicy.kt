package com.civicos.vehicle.obd

/**
 * Política de seguridad: Civic OS sólo envía comandos de lectura.
 *
 * Única excepción: el borrado de códigos (modo 04) cuando el usuario lo pide
 * y lo confirma. No pasa por [isAllowed]; sólo se envía desde
 * [Elm327Connection.clearTroubleCodes], que exige una confirmación explícita.
 * Se bloquean el borrado de códigos (modo 04), pruebas de control (modo 08)
 * y cualquier servicio UDS de escritura, rutina o control de sesión. Del
 * protocolo UDS sólo se permiten la lectura por identificador (0x22) y la
 * lectura de códigos guardados (exactamente 19 02 FF).
 */
object ReadOnlyCommandPolicy {
    /** Modos OBD2 permitidos: datos actuales, freeze frame, DTC y datos del vehículo. */
    private val allowedObdModes = setOf("01", "02", "03", "07", "09", "0A")

    /** Comandos AT de configuración del propio adaptador que son seguros. */
    private val allowedAtCommands = listOf(
        Regex("^ATZ$"), Regex("^ATWS$"), Regex("^ATI$"), Regex("^AT@1$"),
        Regex("^ATE[01]$"), Regex("^ATL[01]$"), Regex("^ATS[01]$"), Regex("^ATH[01]$"),
        Regex("^ATSP[0-9A-C]$"), Regex("^ATDPN?$"), Regex("^ATRV$"), Regex("^ATAT[0-2]$"),
        Regex("^ATST[0-9A-F]{2}$"), Regex("^ATD$"), Regex("^ATPC$"),
        // Encabezado CAN 11 bits: sólo la dirección funcional (7DF) o las físicas de diagnóstico (7E0-7E7).
        Regex("^ATSH(7DF|7E[0-7])$"),
        // CAN 29 bits Honda: prioridad 18, encabezado DA [ECU] F1 y filtro de respuesta 18 DA F1 [ECU].
        // Sólo motor (0E), transmisión (1D) y bolsas de aire (53, únicamente para leer códigos). ATCRA sin argumento quita el filtro.
        Regex("^ATCP18$"), Regex("^ATSH(18)?(DA0EF1|DA1DF1|DA53F1|DB33F1)$"), Regex("^ATCRA(18DAF10E|18DAF11D|18DAF153)?$"),
        // Control de flujo ISO-TP del propio adaptador (sólo cómo recibe respuestas largas).
        Regex("^ATFCSH18(DA0EF1|DA1DF1)$"), Regex("^ATFCSD3000(14|3C)$"), Regex("^ATFCSM[01]$"),
    )

    /**
     * Servicio 0x22 (ReadDataByIdentifier, sólo lectura) con exactamente un
     * identificador de 2 bytes. Se usa para los datos propios de Honda. El dígito final opcional no se
     * manda al auto: le dice al ELM327 cuántas tramas esperar.
     */
    private val readDataByIdentifier = Regex("^22[0-9A-F]{4}[1-9]?$")

    /** Servicio 0x19 (ReadDTCInformation), subfunción 02 con todos los estados. Sólo lee. */
    private const val READ_DTC_BY_STATUS = "1902FF"

    fun isAllowed(command: String): Boolean {
        val normalized = command.trim().uppercase().replace(" ", "")
        if (normalized.isEmpty()) return false
        if (normalized.startsWith("AT")) return allowedAtCommands.any { it.matches(normalized) }
        if (!normalized.matches(Regex("^[0-9A-F]+$")) || normalized.length < 2) return false
        if (readDataByIdentifier.matches(normalized) || normalized == READ_DTC_BY_STATUS) return true
        return normalized.substring(0, 2) in allowedObdModes
    }

    fun requireAllowed(command: String) {
        if (!isAllowed(command)) throw ForbiddenCommandException(command)
    }
}

class ForbiddenCommandException(command: String) :
    SecurityException("Comando bloqueado por la política de sólo lectura: $command")
