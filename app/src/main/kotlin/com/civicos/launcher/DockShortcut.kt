package com.civicos.launcher

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CarRental
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Accesos del dock inferior. Android Auto y CarPlay no pueden incrustarse en
 * otra app: se abre la app de proyección que trae el estéreo (ZLink, AutoKit,
 * CarbitLink, etc.). Si no se detecta con certeza, el usuario la elige una vez.
 */
enum class DockShortcut(
    val label: String,
    val fallbackIcon: ImageVector,
    /** Paquetes conocidos, en orden de preferencia. */
    val knownPackages: List<String> = emptyList(),
    /** Palabras clave en nombre o paquete para detectar apps compatibles. */
    val keywords: List<String> = emptyList(),
    /** Si es true, abre una pantalla interna de Civic OS en lugar de otra app. */
    val internal: Boolean = false,
) {
    ANDROID_AUTO("Android Auto", Icons.Outlined.CarRental, PROJECTION_PACKAGES, PROJECTION_KEYWORDS + listOf("android auto", "androidauto")),
    CARPLAY("CarPlay", Icons.Outlined.PhoneIphone, PROJECTION_PACKAGES, PROJECTION_KEYWORDS + listOf("carplay")),
    MAPS("Maps", Icons.Outlined.Map, listOf("com.google.android.apps.maps"), listOf("maps")),
    WAZE("Waze", Icons.Outlined.Navigation, listOf("com.waze"), listOf("waze")),
    YOUTUBE("YouTube", Icons.Outlined.PlayCircle, listOf("com.google.android.youtube", "app.revanced.android.youtube", "com.liskovsoft.smarttubetv.beta", "com.google.android.apps.youtube.music"), listOf("youtube")),
    NETFLIX("Netflix", Icons.Outlined.OndemandVideo, listOf("com.netflix.mediaclient"), listOf("netflix")),
    OBD2("OBD2", Icons.Outlined.Speed, internal = true),
    /** App de teléfono Bluetooth del estéreo (el nombre cambia según la marca). */
    PHONE(
        "Teléfono", Icons.Outlined.Phone,
        listOf("com.syu.bt", "com.fyt.btphone", "com.android.bluetooth.phone", "com.ts.bt", "com.microntek.bluetooth", "com.google.android.dialer", "com.android.dialer"),
        listOf("bluetooth", "btphone", "bt phone", "teléfono", "telefono", "dialer", "marcador"),
    ),
    CAMERA("Cámara", Icons.Outlined.CameraAlt, emptyList(), listOf("avin", "camera", "cámara", "camara", "reverse", "dvr", "dashcam")),
}

/** Paquetes de proyección vistos en estéreos Android genéricos (no exhaustivo). */
private val PROJECTION_PACKAGES = listOf(
    "com.zjinnova.zlink",
    "com.zjinnova.zlink.main",
    "com.suding.zlink",
    "cn.manstep.phonemirrorBox",
    "com.carbit.link",
    "com.carbit.carlink",
    "com.tlink.app",
    "com.ts.carplay",
    "com.syu.carlink",
    "com.easyconn",
    "net.easyconn",
    "com.autokit.carlink",
)

private val PROJECTION_KEYWORDS = listOf(
    "zlink", "autokit", "carbit", "carlink", "tlink", "phonelink", "phone link", "easyconn",
    "autolink", "auto link", "carplay", "mirror", "cplay", "boxtomirror", "proyecc",
)

object ShortcutResolver {
    /** Candidatos instalados para un acceso, con los paquetes conocidos primero. */
    fun candidates(shortcut: DockShortcut, apps: List<InstalledApp>): List<InstalledApp> {
        if (shortcut.internal) return emptyList()
        val known = shortcut.knownPackages.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
        val byKeyword = apps.filter { app ->
            val haystack = (app.label + " " + app.packageName).lowercase()
            shortcut.keywords.any { haystack.contains(it) } &&
                app.packageName != "com.google.android.projection.gearhead" // app de teléfono, no sirve en el estéreo
        }
        return (known + byKeyword).distinctBy { it.key }
    }
}
