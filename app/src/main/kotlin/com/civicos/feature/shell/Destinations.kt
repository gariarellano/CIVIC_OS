package com.civicos.feature.shell


object Routes {
    const val HOME = "home"
    const val VEHICLE = "vehicle"
    const val VEHICLE_TAB = "vehicle?tab={tab}"
    const val SETTINGS = "settings"
    const val OBD = "obd"
    const val DEVELOPER = "developer"
    const val APPS = "apps"
    const val MEDIA = "media"
    const val PENDING = "pending/{feature}"

    fun vehicle(tab: VehicleTab) = "vehicle?tab=${tab.name}"
    fun pending(feature: PendingFeature) = "pending/${feature.name}"
}

enum class VehicleTab(val label: String) {
    DIAGNOSTICS("Diagnóstico"),
    MAINTENANCE("Mantenimiento"),
    BATTERY("Batería"),
    TRIPS("Consumo y viajes"),
    HONDA("Datos Honda"),
    PERFORMANCE("0 a 100"),
}

/** Módulos que todavía no están implementados y se muestran como pendientes. */
enum class PendingFeature(
    val title: String,
    val phase: String,
    val description: String,
    val requirements: List<String>,
) {
    ASSISTANT(
        "Asistente CIVIC AI", "Fase 2",
        "Respuestas locales con Text-to-Speech y, después, un backend seguro para IA. Nunca se guardarán claves de API en el APK.",
        listOf("Comandos locales y TTS", "Backend propio en Proxmox (PHP 8 + HTTPS)"),
    ),
    MAP_WIDGET(
        "Mapa integrado", "Fase 3",
        "Mapa en vivo dentro de la pantalla de inicio. Por ahora la tarjeta abre Maps o Waze.",
        listOf("Proveedor de mapas sin conexión (p. ej. OpenStreetMap)", "Permiso de ubicación"),
    ),
}
