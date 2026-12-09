package com.civicos.vehicle.obd

import com.civicos.core.model.DtcPriority

/**
 * Base local de descripciones de códigos genéricos SAE. Las descripciones son
 * orientativas: un código indica dónde buscar, no confirma la falla.
 * Los códigos P1xxx específicos de Honda requieren investigación y no se
 * describen todavía.
 */
data class DtcInfo(
    val code: String,
    val description: String,
    val possibleCauses: List<String>,
    val priority: DtcPriority,
    val recommendation: String,
)

object DtcCatalog {
    const val DISCLAIMER =
        "Un código de falla indica el sistema afectado, no confirma la causa. " +
            "Se recomienda una revisión con un técnico antes de reemplazar piezas."

    private val entries: Map<String, DtcInfo> = listOf(
        DtcInfo(
            "P0101", "Rango/rendimiento del circuito del sensor MAF",
            listOf("Sensor MAF sucio", "Fuga de vacío", "Filtro de aire obstruido"),
            DtcPriority.MEDIUM, "Inspeccionar filtro de aire, ductos de admisión y limpiar el sensor MAF.",
        ),
        DtcInfo(
            "P0128", "Temperatura del refrigerante por debajo de la del termostato",
            listOf("Termostato atascado abierto", "Sensor de temperatura del refrigerante", "Nivel de refrigerante bajo"),
            DtcPriority.MEDIUM, "Revisar nivel de refrigerante y funcionamiento del termostato.",
        ),
        DtcInfo(
            "P0133", "Respuesta lenta del sensor de oxígeno (banco 1, sensor 1)",
            listOf("Sensor de oxígeno envejecido", "Fuga en el escape", "Problema de cableado"),
            DtcPriority.MEDIUM, "Revisar fugas en el escape antes del sensor y el estado del sensor A/F.",
        ),
        DtcInfo(
            "P0171", "Mezcla pobre (banco 1)",
            listOf("Fuga de vacío", "Sensor MAF sucio", "Presión de combustible baja", "Inyectores obstruidos"),
            DtcPriority.MEDIUM, "Buscar fugas de vacío y revisar ajustes de combustible.",
        ),
        DtcInfo(
            "P0172", "Mezcla rica (banco 1)",
            listOf("Inyector con fuga", "Sensor MAF defectuoso", "Presión de combustible alta"),
            DtcPriority.MEDIUM, "Revisar inyectores, regulador de presión y sensor MAF.",
        ),
        DtcInfo(
            "P0300", "Fallo de encendido aleatorio o múltiple",
            listOf("Bujías desgastadas", "Bobinas de encendido", "Fuga de vacío", "Combustible de mala calidad"),
            DtcPriority.HIGH, "Evitar cargas altas; revisar bujías y bobinas pronto. Puede dañar el catalizador.",
        ),
        DtcInfo(
            "P0301", "Fallo de encendido en el cilindro 1",
            listOf("Bujía", "Bobina", "Inyector", "Compresión baja"),
            DtcPriority.HIGH, "Intercambiar bobina/bujía con otro cilindro para aislar la causa.",
        ),
        DtcInfo(
            "P0302", "Fallo de encendido en el cilindro 2",
            listOf("Bujía", "Bobina", "Inyector", "Compresión baja"),
            DtcPriority.HIGH, "Intercambiar bobina/bujía con otro cilindro para aislar la causa.",
        ),
        DtcInfo(
            "P0303", "Fallo de encendido en el cilindro 3",
            listOf("Bujía", "Bobina", "Inyector", "Compresión baja"),
            DtcPriority.HIGH, "Intercambiar bobina/bujía con otro cilindro para aislar la causa.",
        ),
        DtcInfo(
            "P0304", "Fallo de encendido en el cilindro 4",
            listOf("Bujía", "Bobina", "Inyector", "Compresión baja"),
            DtcPriority.HIGH, "Intercambiar bobina/bujía con otro cilindro para aislar la causa.",
        ),
        DtcInfo(
            "P0420", "Eficiencia del catalizador por debajo del umbral (banco 1)",
            listOf("Catalizador degradado", "Sensor de oxígeno posterior", "Fuga en el escape"),
            DtcPriority.MEDIUM, "Verificar sensores de oxígeno y fugas antes de reemplazar el catalizador.",
        ),
        DtcInfo(
            "P0455", "Fuga grande en el sistema EVAP",
            listOf("Tapón de combustible flojo o dañado", "Manguera EVAP", "Válvula de purga"),
            DtcPriority.LOW, "Revisar que el tapón de combustible cierre correctamente.",
        ),
        DtcInfo(
            "P0456", "Fuga muy pequeña en el sistema EVAP",
            listOf("Tapón de combustible", "Sello del cánister", "Manguera EVAP agrietada"),
            DtcPriority.LOW, "Revisar el tapón de combustible y mangueras EVAP.",
        ),
        DtcInfo(
            "P0505", "Sistema de control de ralentí",
            listOf("Cuerpo de aceleración sucio", "Fuga de vacío", "Válvula IAC"),
            DtcPriority.MEDIUM, "Limpiar cuerpo de aceleración y revisar fugas de vacío.",
        ),
        DtcInfo(
            "P0562", "Voltaje del sistema bajo",
            listOf("Batería débil", "Alternador", "Conexiones de batería sueltas o sulfatadas"),
            DtcPriority.HIGH, "Probar batería y sistema de carga con un multímetro o probador.",
        ),
        DtcInfo(
            "P0563", "Voltaje del sistema alto",
            listOf("Regulador del alternador", "Conexión a tierra deficiente"),
            DtcPriority.HIGH, "Revisar el regulador de voltaje del alternador.",
        ),
        DtcInfo(
            "P0700", "Falla en el sistema de control de la transmisión",
            listOf("La TCM registró un código propio", "Sensor de la transmisión", "Solenoide"),
            DtcPriority.HIGH, "Leer los códigos específicos de la transmisión con un escáner compatible.",
        ),
        DtcInfo(
            "U0100", "Pérdida de comunicación con el ECM/PCM",
            listOf("Problema de cableado CAN", "Alimentación del módulo", "Módulo defectuoso"),
            DtcPriority.HIGH, "Revisar conectores, tierras y alimentación de los módulos.",
        ),
    ).associateBy { it.code }

    fun lookup(code: String): DtcInfo? = entries[code.uppercase()]

    fun describe(code: String): DtcInfo = lookup(code) ?: DtcInfo(
        code = code.uppercase(),
        description = if (code.length == 5 && (code[1] == '1' || code[1] == '3')) {
            "Código específico del fabricante (pendiente de investigación para Honda)"
        } else {
            "Código sin descripción en la base local"
        },
        possibleCauses = emptyList(),
        priority = DtcPriority.MEDIUM,
        recommendation = "Consultar el manual de servicio o un técnico especializado.",
    )
}
