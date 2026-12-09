package com.civicos.feature.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val HOME = "home"
    const val VEHICLE = "vehicle"
    const val VEHICLE_TAB = "vehicle?tab={tab}"
    const val SETTINGS = "settings"
    const val OBD = "obd"
    const val DEVELOPER = "developer"
    const val PENDING = "pending/{feature}"

    fun vehicle(tab: VehicleTab) = "vehicle?tab=${tab.name}"
    fun pending(feature: PendingFeature) = "pending/${feature.name}"
}

enum class VehicleTab(val label: String) { DIAGNOSTICS("Diagnóstico"), BATTERY("Batería"), TIRES("Neumáticos") }

/** Barra de navegación inferior persistente. */
enum class BottomDestination(val label: String, val icon: ImageVector, val route: String) {
    HOME("Inicio", Icons.Outlined.Home, Routes.HOME),
    VEHICLE("Vehículo", Icons.Outlined.DirectionsCar, Routes.vehicle(VehicleTab.DIAGNOSTICS)),
    NAVIGATION("Navegación", Icons.Outlined.Map, Routes.pending(PendingFeature.NAVIGATION)),
    MUSIC("Música", Icons.Outlined.LibraryMusic, Routes.pending(PendingFeature.MUSIC)),
    CAMERAS("Cámaras", Icons.Outlined.Videocam, Routes.pending(PendingFeature.CAMERAS)),
    ASSISTANT("Asistente IA", Icons.Outlined.SmartToy, Routes.pending(PendingFeature.ASSISTANT)),
    APPS("Aplicaciones", Icons.Outlined.Apps, Routes.pending(PendingFeature.APPS)),
    SETTINGS("Configuración", Icons.Outlined.Settings, Routes.SETTINGS),
    ;

    companion object {
        /** Determina qué elemento resaltar según la ruta actual. */
        fun forRoute(route: String?, args: String?): BottomDestination = when {
            route == null || route == Routes.HOME -> HOME
            route.startsWith(Routes.VEHICLE) -> VEHICLE
            route == Routes.SETTINGS || route == Routes.OBD || route == Routes.DEVELOPER -> SETTINGS
            route == Routes.PENDING -> when (args) {
                PendingFeature.NAVIGATION.name -> NAVIGATION
                PendingFeature.MUSIC.name -> MUSIC
                PendingFeature.CAMERAS.name -> CAMERAS
                PendingFeature.ASSISTANT.name -> ASSISTANT
                PendingFeature.APPS.name -> APPS
                else -> HOME
            }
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
    NAVIGATION(
        "Navegación", "Fase 3",
        "Mapa con posición GPS, rutas y registro de viajes.",
        listOf("Verificar el GPS del estéreo", "Elegir proveedor de mapas sin conexión", "Permiso de ubicación"),
    ),
    MUSIC(
        "Música", "Fase 3",
        "Control multimedia, Bluetooth A2DP y botones del volante.",
        listOf("Investigar cómo el estéreo expone los controles del volante", "Integración con MediaSession"),
    ),
    CAMERAS(
        "Cámaras", "Fase 4",
        "Dashcam delantera/trasera y cámaras 360°. La cámara de reversa original no se modifica.",
        listOf("Hardware de cámaras USB/AHD", "Verificar capacidades de video del estéreo"),
    ),
    ASSISTANT(
        "Asistente CIVIC AI", "Fase 2",
        "Respuestas locales con Text-to-Speech y, después, un backend seguro para IA. Nunca se guardarán claves de API en el APK.",
        listOf("Comandos locales y TTS", "Backend propio en Proxmox (PHP 8 + HTTPS)"),
    ),
    APPS(
        "Aplicaciones", "Fase 2",
        "Lanzador de aplicaciones instaladas en el estéreo y modo launcher principal.",
        listOf("Consulta de paquetes instalados", "Filtro HOME/DEFAULT en el manifiesto"),
    ),
}
