package com.civicos.vehicle.obd

/** Protocolos OBD2 reportados por ATDPN. */
enum class Elm327Protocol(val code: Char, val label: String, val isCan: Boolean) {
    AUTO('0', "Automático", false),
    SAE_J1850_PWM('1', "SAE J1850 PWM", false),
    SAE_J1850_VPW('2', "SAE J1850 VPW", false),
    ISO_9141_2('3', "ISO 9141-2", false),
    ISO_14230_4_KWP_5BAUD('4', "ISO 14230-4 KWP (5 baudios)", false),
    ISO_14230_4_KWP_FAST('5', "ISO 14230-4 KWP (rápido)", false),
    ISO_15765_4_CAN_11_500('6', "ISO 15765-4 CAN 11 bits 500 kbps", true),
    ISO_15765_4_CAN_29_500('7', "ISO 15765-4 CAN 29 bits 500 kbps", true),
    ISO_15765_4_CAN_11_250('8', "ISO 15765-4 CAN 11 bits 250 kbps", true),
    ISO_15765_4_CAN_29_250('9', "ISO 15765-4 CAN 29 bits 250 kbps", true),
    SAE_J1939_CAN('A', "SAE J1939 CAN", true),
    ;

    companion object {
        /** Interpreta la respuesta de ATDPN, p. ej. "A6" (automático, protocolo 6) o "6". */
        fun fromDpn(response: String): Elm327Protocol? {
            val compact = response.trim().uppercase().replace(" ", "")
            val code = when {
                compact.length == 2 && compact[0] == 'A' -> compact[1]
                compact.length == 1 -> compact[0]
                else -> return null
            }
            return entries.firstOrNull { it.code == code && it != AUTO }
        }
    }
}
