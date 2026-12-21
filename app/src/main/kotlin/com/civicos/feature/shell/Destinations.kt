package com.civicos.feature.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val HOME = "home"
    const val SPORT = "sport?tab={tab}"
    const val HEALTH = "health?tab={tab}"
    const val TRIPS = "trips"
    const val SETTINGS = "settings"
    const val OBD = "obd"
    const val DEVELOPER = "developer"
    const val HONDA_LAB = "honda_lab"
    const val APPS = "apps"
    const val MEDIA = "media"
    const val PENDING = "pending/{feature}"

    fun sport(tab: SportTab = SportTab.DASHBOARD) = "sport?tab=${tab.name}"
    fun health(tab: HealthTab = HealthTab.SUMMARY) = "health?tab=${tab.name}"
    fun pending(feature: PendingFeature) = "pending/${feature.name}"

    /** Las pestañas del antiguo menú Vehículo ahora viven en Sport, Salud, Viajes y Ajustes. */
    fun vehicle(tab: VehicleTab): String = when (tab) {
        VehicleTab.DIAGNOSTICS -> health(HealthTab.CODES)
        VehicleTab.MAINTENANCE -> health(HealthTab.MAINTENANCE)
        VehicleTab.BATTERY -> health(HealthTab.BATTERY)
        VehicleTab.TRIPS -> TRIPS
        VehicleTab.HONDA -> HONDA_LAB
        VehicleTab.PERFORMANCE -> sport(SportTab.LAUNCH)
        VehicleTab.SPORT -> sport(SportTab.DASHBOARD)
    }
}

/** Pantallas del antiguo menú Vehículo (se conserva para los accesos directos). */
enum class VehicleTab(val label: String) {
    DIAGNOSTICS("Diagnóstico"),
    MAINTENANCE("Mantenimiento"),
    BATTERY("Batería"),
    TRIPS("Consumo y viajes"),
    HONDA("Datos Honda"),
    PERFORMANCE("0 a 100"),
    SPORT("Deportivo"),
}

/** Pestañas de la sección Sport. */
enum class SportTab(val label: String) {
    DASHBOARD("Turbo y sonido"),
    LAUNCH("0 a 100 km/h"),
}

/** Pestañas de la sección Salud del auto. */
enum class HealthTab(val label: String) {
    SUMMARY("Resumen"),
    CODES("Códigos y datos"),
    BATTERY("Batería"),
    MAINTENANCE("Mantenimiento"),
}

/** Menú lateral: seis secciones y Ajustes al fondo (íconos grandes para usarse manejando). */
enum class RailDestination(val label: String, val icon: ImageVector, val route: String) {
    HOME("Inicio", Icons.Outlined.Home, Routes.HOME),
    SPORT("Sport", Icons.Outlined.Speed, Routes.sport()),
    HEALTH("Salud", Icons.Outlined.MonitorHeart, Routes.health()),
    TRIPS("Viajes", Icons.Outlined.Route, Routes.TRIPS),
    MUSIC("Media", Icons.Outlined.LibraryMusic, Routes.MEDIA),
    APPS("Apps", Icons.Outlined.Apps, Routes.APPS),
    SETTINGS("Ajustes", Icons.Outlined.Settings, Routes.SETTINGS),
    ;

    companion object {
        fun forRoute(route: String?): RailDestination = when {
            route == null || route == Routes.HOME -> HOME
            route.startsWith("sport") -> SPORT
            route.startsWith("health") -> HEALTH
            route == Routes.TRIPS -> TRIPS
            route == Routes.MEDIA -> MUSIC
            route == Routes.APPS || route == Routes.PENDING -> APPS
            route == Routes.SETTINGS || route == Routes.OBD || route == Routes.DEVELOPER || route == Routes.HONDA_LAB -> SETTINGS
            else -> HOME
        }
    }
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
