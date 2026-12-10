package com.civicos.feature.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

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

enum class VehicleTab(val label: String) { DIAGNOSTICS("Diagnóstico"), BATTERY("Batería"), TIRES("Neumáticos") }

/** Menú lateral persistente (íconos grandes para usarse manejando). */
enum class RailDestination(val label: String, val icon: ImageVector, val route: String?) {
    HOME("Inicio", Icons.Outlined.Home, Routes.HOME),
    VEHICLE("Vehículo", Icons.Outlined.DirectionsCar, Routes.vehicle(VehicleTab.DIAGNOSTICS)),
    /** Abre la app de navegación elegida (Maps/Waze); no tiene pantalla propia. */
    NAVIGATION("Navegación", Icons.Outlined.Navigation, null),
    MUSIC("Música", Icons.Outlined.LibraryMusic, Routes.MEDIA),
    APPS("Apps", Icons.Outlined.Apps, Routes.APPS),
    SETTINGS("Ajustes", Icons.Outlined.Settings, Routes.SETTINGS),
    ;

    companion object {
        fun forRoute(route: String?): RailDestination = when {
            route == null || route == Routes.HOME -> HOME
            route.startsWith(Routes.VEHICLE) -> VEHICLE
            route == Routes.MEDIA -> MUSIC
            route == Routes.APPS || route == Routes.PENDING -> APPS
            route == Routes.SETTINGS || route == Routes.OBD || route == Routes.DEVELOPER -> SETTINGS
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
    TRIPS(
        "Historial de viajes", "Fase 2",
        "Registro de viajes con distancia, duración, consumo estimado y exportación CSV/JSON.",
        listOf("Detección de inicio y fin de viaje", "Permiso de ubicación para la ruta (opcional)"),
    ),
    MAP_WIDGET(
        "Mapa integrado", "Fase 3",
        "Mapa en vivo dentro de la pantalla de inicio. Por ahora la tarjeta abre Maps o Waze.",
        listOf("Proveedor de mapas sin conexión (p. ej. OpenStreetMap)", "Permiso de ubicación"),
    ),
}
