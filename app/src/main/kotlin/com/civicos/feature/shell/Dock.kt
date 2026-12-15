package com.civicos.feature.shell

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.StatusDot
import com.civicos.core.designsystem.neonFrame
import com.civicos.core.model.ConnectionState
import com.civicos.launcher.DockShortcut

/** Botones del dock HUD. Los que abren otra app se pueden cambiar manteniendo presionado. */
enum class DockItem(val label: String, val icon: ImageVector, val shortcut: DockShortcut? = null, val route: String? = null) {
    NAVIGATION("Navegación", Icons.Outlined.NearMe, shortcut = DockShortcut.MAPS),
    MUSIC("Música", Icons.Outlined.LibraryMusic, route = Routes.MEDIA),
    PHONE("Teléfono", Icons.Outlined.Phone, shortcut = DockShortcut.PHONE),
    ANDROID_AUTO("Android Auto", Icons.Outlined.Navigation, shortcut = DockShortcut.ANDROID_AUTO),
    CARPLAY("CarPlay", Icons.Outlined.PhoneIphone, shortcut = DockShortcut.CARPLAY),
    VEHICLE("Datos del Auto", Icons.Outlined.DirectionsCar, route = Routes.vehicle(VehicleTab.DIAGNOSTICS)),
    SETTINGS("Ajustes", Icons.Outlined.Settings, route = Routes.SETTINGS),
    ;

    fun isSelected(currentRoute: String?): Boolean = when (this) {
        MUSIC -> currentRoute == Routes.MEDIA
        VEHICLE -> currentRoute?.startsWith(Routes.VEHICLE) == true
        SETTINGS -> currentRoute == Routes.SETTINGS || currentRoute == Routes.OBD || currentRoute == Routes.DEVELOPER
        else -> false
    }
}

/** Dock inferior con siete botones grandes de neón. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Dock(
    currentRoute: String?,
    onOpen: (DockItem) -> Unit,
    onLongPress: (DockShortcut) -> Unit,
) {
    val colors = CivicTheme.colors
    Row(
        Modifier.fillMaxWidth().height(112.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DockItem.entries.forEach { item ->
            val selected = item.isSelected(currentRoute)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .dockBevel(colors.primary, selected)
                    .neonFrame(colors.primary, corner = 16.dp, glow = if (selected) 1.6f else 0.7f, fill = false)
                    .clip(RoundedCornerShape(16.dp))
                    .combinedClickable(
                        onClick = { onOpen(item) },
                        onLongClick = item.shortcut?.let { s -> { onLongPress(s) } },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(item.icon, contentDescription = item.label, tint = if (selected) colors.primary else colors.text, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(4.dp))
                Text(item.label, color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Franja inferior: acceso al auto, marca CIVIC al centro, estado del OBD2 y alertas. */
@Composable
fun BottomStrip(state: VehicleUiState, onVehicle: () -> Unit, onObd: () -> Unit, onWarnings: () -> Unit) {
    val colors = CivicTheme.colors
    Box(Modifier.fillMaxWidth().height(44.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val red = colors.primary
            val half = 150.dp.toPx()
            val slant = 26.dp.toPx()
            val cx = w / 2
            val panel = Path().apply {
                moveTo(cx - half, 2f)
                lineTo(cx + half, 2f)
                lineTo(cx + half + slant, h)
                lineTo(cx - half - slant, h)
                close()
            }
            drawPath(panel, Brush.verticalGradient(listOf(Color(0xFF070607), Color(0xFF1A0B0E))))
            drawPath(panel, red, style = Stroke(width = 2f))
            drawLine(Brush.horizontalGradient(listOf(Color.Transparent, red), startX = 0f, endX = cx - half), Offset(0f, 2f), Offset(cx - half, 2f), strokeWidth = 2f)
            drawLine(Brush.horizontalGradient(listOf(red, Color.Transparent), startX = cx + half, endX = w), Offset(cx + half, 2f), Offset(w, 2f), strokeWidth = 2f)
        }
        Row(
            Modifier.align(Alignment.CenterStart).padding(start = 120.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onVehicle).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.DirectionsCar, "Vehículo", tint = colors.text, modifier = Modifier.size(30.dp))
        }
        Text(
            "CIVIC", color = Color(0xFFDADDE3), fontSize = 26.sp, fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic, letterSpacing = 6.sp, modifier = Modifier.align(Alignment.Center),
        )
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 110.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onObd).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Memory, "OBD2", tint = colors.text, modifier = Modifier.size(28.dp))
                Text("OBD", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                StatusDot(
                    when (state.connection) {
                        is ConnectionState.Connected -> colors.success
                        is ConnectionState.Connecting, is ConnectionState.Initializing, is ConnectionState.Reconnecting -> colors.warning
                        is ConnectionState.Failed -> colors.danger
                        ConnectionState.Disconnected -> colors.secondaryText
                    },
                    size = 12.dp,
                )
            }
            Spacer(Modifier.width(40.dp))
            Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onWarnings).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Icon(
                    Icons.Outlined.ReportProblem, "Alertas",
                    tint = if (state.warnings.isNotEmpty()) colors.danger else colors.text,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

/**
 * Relieve del botón del dock: degradado metálico oscuro (más claro arriba),
 * reflejo fino en la orilla superior y una línea roja encendida abajo.
 */
private fun Modifier.dockBevel(red: Color, selected: Boolean): Modifier = drawBehind {
    val r = 16.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF2C2A2E), Color(0xFF141215), Color(0xFF0A0809))),
        cornerRadius = CornerRadius(r, r),
    )
    // Reflejo superior.
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), endY = size.height * 0.35f),
        cornerRadius = CornerRadius(r, r),
    )
    // Brillo rojo desde abajo.
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, red.copy(alpha = if (selected) 0.45f else 0.22f)),
            startY = size.height * 0.55f, endY = size.height,
        ),
        cornerRadius = CornerRadius(r, r),
    )
    val y = size.height - 2.dp.toPx()
    drawLine(
        Brush.horizontalGradient(listOf(Color.Transparent, red, Color.Transparent)),
        Offset(r, y), Offset(size.width - r, y), strokeWidth = if (selected) 3.dp.toPx() else 2.dp.toPx(),
    )
}
