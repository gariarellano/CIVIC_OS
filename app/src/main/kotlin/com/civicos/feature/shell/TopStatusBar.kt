package com.civicos.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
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

@Composable
fun TopStatusBar(state: VehicleUiState, onOpenObd: () -> Unit) {
    val colors = CivicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(Brush.verticalGradient(listOf(colors.surface, colors.background)))
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = colors.text, fontWeight = FontWeight.Bold)) { append("CIVIC ") }
                withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.Light)) { append("OS") }
            },
            fontSize = 20.sp,
            letterSpacing = 4.sp,
        )
        Spacer(Modifier.width(16.dp))
        DataSourceBadge(state.snapshot.source, stale = state.isStale)
        Spacer(Modifier.weight(1f))

        ObdIndicator(state, onOpenObd)
        Spacer(Modifier.width(14.dp))
        SystemIcon(if (state.system.bluetoothOn) Icons.Outlined.Bluetooth else Icons.Outlined.BluetoothDisabled, state.system.bluetoothOn, "Bluetooth")
        SystemIcon(if (state.system.wifiConnected) Icons.Outlined.Wifi else Icons.Outlined.WifiOff, state.system.wifiConnected, "WiFi")
        SystemIcon(if (state.system.gpsEnabled) Icons.Outlined.GpsFixed else Icons.Outlined.GpsOff, state.system.gpsEnabled, "GPS")
        Spacer(Modifier.width(10.dp))
        val outside = state.snapshot.outsideTempC
        if (outside != null) {
            Icon(Icons.Outlined.Thermostat, contentDescription = "Temperatura exterior", tint = colors.secondaryText, modifier = Modifier.size(18.dp))
            Text(
                UnitFormatter.temperature(outside, state.preferences.units.temperature),
                color = colors.secondaryText, style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.width(14.dp))
        }
        NotificationCenter(state)
        Spacer(Modifier.width(14.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(TimeFormat.time(state.nowMs), color = colors.text, style = MaterialTheme.typography.titleLarge)
            Text(TimeFormat.date(state.nowMs), color = colors.secondaryText, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ObdIndicator(state: VehicleUiState, onClick: () -> Unit) {
    val colors = CivicTheme.colors
    val (label, color) = when (val c = state.connection) {
        is ConnectionState.Connected ->
            if (state.snapshot.source == DataSourceType.SIMULATOR) "SIMULADOR" to colors.warning else "OBD2" to colors.success
        is ConnectionState.Connecting, is ConnectionState.Initializing -> "CONECTANDO" to colors.primary
        is ConnectionState.Reconnecting -> "RECONECTANDO (${c.attempt})" to colors.warning
        is ConnectionState.Failed -> "OBD2 ERROR" to colors.danger
        ConnectionState.Disconnected -> "OBD2 N/D" to colors.secondaryText
    }
    Row(
        Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color)
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SystemIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, description: String) {
    val colors = CivicTheme.colors
    Icon(
        icon, contentDescription = description,
        tint = if (active) colors.primary else colors.secondaryText.copy(alpha = 0.5f),
        modifier = Modifier.padding(horizontal = 5.dp).size(20.dp),
    )
}

@Composable
private fun NotificationCenter(state: VehicleUiState) {
    val colors = CivicTheme.colors
    var open by remember { mutableStateOf(false) }
    val count = state.warnings.size
    Box {
        Row(
            Modifier.clip(CircleShape).clickable { open = true }.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (count > 0) Icons.Outlined.NotificationsActive else Icons.Outlined.Notifications,
                contentDescription = "Notificaciones",
                tint = if (count > 0) colors.warning else colors.secondaryText,
                modifier = Modifier.size(22.dp),
            )
            if (count > 0) {
                Box(
                    Modifier.clip(CircleShape).background(colors.danger).padding(horizontal = 6.dp, vertical = 1.dp),
                ) { Text("$count", color = Color.White, style = MaterialTheme.typography.labelSmall) }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.widthIn(min = 280.dp)) {
            if (state.warnings.isEmpty()) {
                DropdownMenuItem(text = { Text("Sin notificaciones") }, onClick = { open = false })
            } else {
                state.warnings.forEach { w ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusDot(colors.warning)
                                Text(w.label + if (state.snapshot.source.isSimulated) " (simulado)" else "")
                            }
                        },
                        onClick = { open = false },
                    )
                }
            }
        }
    }
}
