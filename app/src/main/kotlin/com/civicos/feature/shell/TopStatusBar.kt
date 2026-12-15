package com.civicos.feature.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothDisabled
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.GpsOff
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.common.TimeFormat
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.DataSourceBadge
import com.civicos.core.designsystem.StatusDot
import com.civicos.core.model.UnitFormatter

/**
 * Barra superior HUD: inicio, apps y origen de datos a la izquierda; marca
 * CIVIC OS al centro en un panel con orilla de neón; estado del equipo,
 * voltaje y hora a la derecha.
 */
@Composable
fun TopStatusBar(state: VehicleUiState, onHome: () -> Unit, onApps: () -> Unit) {
    val colors = CivicTheme.colors
    Box(Modifier.fillMaxWidth().height(64.dp)) {
        // Panel central en forma de trapecio con orilla roja brillante.
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val red = colors.primary
            val top = 0f
            val bottom = h - 4f
            val half = 250.dp.toPx()
            val slant = 34.dp.toPx()
            val cx = w / 2
            val panel = Path().apply {
                moveTo(cx - half - slant, top)
                lineTo(cx + half + slant, top)
                lineTo(cx + half, bottom)
                lineTo(cx - half, bottom)
                close()
            }
            drawPath(panel, Brush.verticalGradient(listOf(Color(0xFF1A0B0E), Color(0xFF070607))))
            for (i in 3 downTo 1) drawPath(panel, red.copy(alpha = 0.08f), style = Stroke(width = i * 4f))
            drawPath(panel, red, style = Stroke(width = 2.5f))
            // Líneas que salen del panel hacia las orillas.
            drawLine(Brush.horizontalGradient(listOf(Color.Transparent, red), startX = 0f, endX = cx - half - slant), Offset(0f, h - 2f), Offset(cx - half, h - 2f), strokeWidth = 2f)
            drawLine(Brush.horizontalGradient(listOf(red, Color.Transparent), startX = cx + half + slant, endX = w), Offset(cx + half, h - 2f), Offset(w, h - 2f), strokeWidth = 2f)
        }
        Row(Modifier.align(Alignment.CenterStart).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            TopButton(Icons.Outlined.Home, "Inicio", onHome)
            Box(Modifier.width(1.dp).height(30.dp).background(colors.outline))
            TopButton(Icons.Outlined.Apps, "Apps", onApps)
            Spacer(Modifier.width(10.dp))
            DataSourceBadge(state.snapshot.source, stale = state.isStale)
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color(0xFFEDEFF3))) { append("CIVIC ") }
                    withStyle(SpanStyle(color = colors.primary)) { append("OS") }
                },
                fontSize = 34.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, letterSpacing = 3.sp,
            )
            Text("9TH  GENERATION", color = colors.secondaryText, fontSize = 11.sp, letterSpacing = 5.sp)
        }
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            SystemIcon(if (state.system.bluetoothOn) Icons.Outlined.Bluetooth else Icons.Outlined.BluetoothDisabled, state.system.bluetoothOn, "Bluetooth")
            SystemIcon(if (state.system.wifiConnected) Icons.Outlined.Wifi else Icons.Outlined.WifiOff, state.system.wifiConnected, "WiFi")
            SystemIcon(if (state.system.gpsEnabled) Icons.Outlined.GpsFixed else Icons.Outlined.GpsOff, state.system.gpsEnabled, "GPS")
            Icon(Icons.Outlined.BatteryChargingFull, "Voltaje", tint = colors.text, modifier = Modifier.padding(start = 6.dp).size(26.dp))
            Text(UnitFormatter.voltage(state.snapshot.batteryVoltage), color = colors.text, fontSize = 20.sp, modifier = Modifier.padding(end = 4.dp))
            NotificationCenter(state)
            Box(Modifier.width(1.dp).height(34.dp).background(colors.outline))
            Spacer(Modifier.width(12.dp))
            Text(TimeFormat.time(state.nowMs), color = colors.text, fontSize = 36.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun TopButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = CivicTheme.colors.text, modifier = Modifier.size(34.dp))
    }
}

@Composable
private fun SystemIcon(icon: ImageVector, active: Boolean, description: String) {
    val colors = CivicTheme.colors
    Icon(
        icon, contentDescription = description,
        tint = if (active) colors.text else colors.secondaryText.copy(alpha = 0.45f),
        modifier = Modifier.padding(horizontal = 6.dp).size(26.dp),
    )
}

@Composable
private fun NotificationCenter(state: VehicleUiState) {
    val colors = CivicTheme.colors
    var open by remember { mutableStateOf(false) }
    val count = state.warnings.size
    Box {
        Row(
            Modifier.clip(CircleShape).clickable { open = true }.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (count > 0) Icons.Outlined.NotificationsActive else Icons.Outlined.Notifications,
                contentDescription = "Notificaciones",
                tint = if (count > 0) colors.warning else colors.secondaryText,
                modifier = Modifier.size(28.dp),
            )
            if (count > 0) {
                Box(Modifier.clip(CircleShape).background(colors.primary).padding(horizontal = 7.dp, vertical = 1.dp)) {
                    Text("$count", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.widthIn(min = 340.dp)) {
            if (state.warnings.isEmpty()) {
                DropdownMenuItem(text = { Text("Sin notificaciones", fontSize = 20.sp) }, onClick = { open = false })
            } else {
                state.warnings.forEach { w ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatusDot(colors.warning, size = 10.dp)
                                Text(w.label + if (state.snapshot.source.isSimulated) " (simulado)" else "", fontSize = 20.sp)
                            }
                        },
                        onClick = { open = false },
                    )
                }
            }
        }
    }
}
