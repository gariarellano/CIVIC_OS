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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothDisabled
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.GpsOff
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.UnitFormatter

/** Barra superior: hora, marca CIVIC OS al centro y estado del sistema. */
@Composable
fun TopStatusBar(state: VehicleUiState, onOpenObd: () -> Unit) {
    val colors = CivicTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .height(92.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF111216), colors.background))),
    ) {
        // Líneas rojas decorativas a los lados del logotipo.
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height * 0.80f
            val cx = size.width / 2
            val red = colors.primary
            drawLine(Brush.horizontalGradient(listOf(Color.Transparent, red), startX = cx - 420f, endX = cx - 170f), Offset(cx - 420f, y), Offset(cx - 170f, y), strokeWidth = 3f)
            drawLine(Brush.horizontalGradient(listOf(red, Color.Transparent), startX = cx + 170f, endX = cx + 420f), Offset(cx + 170f, y), Offset(cx + 420f, y), strokeWidth = 3f)
            drawLine(colors.outline, Offset(0f, size.height - 1), Offset(size.width, size.height - 1), strokeWidth = 1f)
        }
        // Izquierda: hora y fecha
        Row(Modifier.align(Alignment.CenterStart).padding(start = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(TimeFormat.time(state.nowMs), color = colors.text, fontSize = 40.sp, fontWeight = FontWeight.SemiBold)
                Text(TimeFormat.date(state.nowMs).replaceFirstChar { it.uppercase() }, color = colors.secondaryText, fontSize = 18.sp)
            }
            state.snapshot.outsideTempC?.let { t ->
                Spacer(Modifier.width(24.dp))
                Box(Modifier.width(1.dp).height(48.dp).background(colors.outline))
                Spacer(Modifier.width(20.dp))
                Icon(Icons.Outlined.Thermostat, null, tint = colors.secondaryText, modifier = Modifier.size(28.dp))
                Text(UnitFormatter.temperature(t, state.preferences.units.temperature), color = colors.text, fontSize = 28.sp)
            }
        }
        // Centro: marca
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color(0xFFE6E8EC))) { append("CIVIC ") }
                    withStyle(SpanStyle(color = colors.primary)) { append("OS") }
                },
                fontSize = 40.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, letterSpacing = 4.sp,
            )
            Text("Civic LX 2013", color = colors.secondaryText, fontSize = 16.sp, letterSpacing = 2.sp)
        }
        // Derecha: estado
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            DataSourceBadge(state.snapshot.source, stale = state.isStale)
            Spacer(Modifier.width(12.dp))
            ObdIndicator(state, onOpenObd)
            Spacer(Modifier.width(8.dp))
            SystemIcon(if (state.system.bluetoothOn) Icons.Outlined.Bluetooth else Icons.Outlined.BluetoothDisabled, state.system.bluetoothOn, "Bluetooth")
            SystemIcon(if (state.system.wifiConnected) Icons.Outlined.Wifi else Icons.Outlined.WifiOff, state.system.wifiConnected, "WiFi")
            SystemIcon(if (state.system.gpsEnabled) Icons.Outlined.GpsFixed else Icons.Outlined.GpsOff, state.system.gpsEnabled, "GPS")
            NotificationCenter(state)
        }
    }
}

@Composable
private fun ObdIndicator(state: VehicleUiState, onClick: () -> Unit) {
    val colors = CivicTheme.colors
    val (label, color) = when (val c = state.connection) {
        is ConnectionState.Connected ->
            if (state.snapshot.source == DataSourceType.SIMULATOR) "SIM" to colors.warning else "OBD2" to colors.success
        is ConnectionState.Connecting, is ConnectionState.Initializing -> "OBD2…" to colors.accent
        is ConnectionState.Reconnecting -> "OBD2 (${c.attempt})" to colors.warning
        is ConnectionState.Failed -> "OBD2 ✕" to colors.danger
        ConnectionState.Disconnected -> "OBD2 N/D" to colors.secondaryText
    }
    Row(
        Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color, size = 12.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SystemIcon(icon: ImageVector, active: Boolean, description: String) {
    val colors = CivicTheme.colors
    Icon(
        icon, contentDescription = description,
        tint = if (active) colors.text else colors.secondaryText.copy(alpha = 0.45f),
        modifier = Modifier.padding(horizontal = 8.dp).size(30.dp),
    )
}

@Composable
private fun NotificationCenter(state: VehicleUiState) {
    val colors = CivicTheme.colors
    var open by remember { mutableStateOf(false) }
    val count = state.warnings.size
    Box {
        Row(
            Modifier.clip(CircleShape).clickable { open = true }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (count > 0) Icons.Outlined.NotificationsActive else Icons.Outlined.Notifications,
                contentDescription = "Notificaciones",
                tint = if (count > 0) colors.warning else colors.secondaryText,
                modifier = Modifier.size(32.dp),
            )
            if (count > 0) {
                Box(Modifier.clip(CircleShape).background(colors.primary).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("$count", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
