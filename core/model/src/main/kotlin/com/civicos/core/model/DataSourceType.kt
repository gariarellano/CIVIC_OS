package com.civicos.core.model

/**
 * Origen de los datos vehiculares. Todo valor mostrado en la interfaz debe
 * conservar su origen para que nunca se confundan datos simulados con reales.
 */
enum class DataSourceType {
    /** Sin fuente activa: todos los valores se muestran como N/D. */
    NONE,

    /** Simulador interno de Civic OS. Los datos NO son reales. */
    SIMULATOR,

    /** Adaptador ELM327 por Bluetooth Classic (SPP). */
    OBD_BLUETOOTH,
    ;

    val isSimulated: Boolean get() = this == SIMULATOR
    val isReal: Boolean get() = this == OBD_BLUETOOTH
}
