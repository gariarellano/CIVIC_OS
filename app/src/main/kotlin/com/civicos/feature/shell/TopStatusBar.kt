package com.civicos.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothDisabled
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.common.TimeFormat
import com.civicos.core.designsystem.CivicPalette
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.StatusDot
import com.civicos.core.designsystem.contentOn
import com.civicos.core.designsystem.figureStyle
import com.civicos.core.designsystem.topPlate
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.dashboard.HomeNotice
import com.civicos.feature.dashboard.NoticePlate

/** Alto de la barra superior. */
val TopBarHeight = 64.dp

/**
 * Hora y clima a la izquierda, logotipo al centro y conexión con el auto a la derecha. En la
 * sección Sport el logotipo cede su lugar al interruptor Confort / Sport, y en Inicio a los avisos.
 */
@Composable
fun TopStatusBar(
    state: VehicleUiState,
    showModeSwitch: Boolean,
    sportOn: Boolean,
    onSportChange: (Boolean) -> Unit,
    onOpenObd: () -> Unit,
    /** Aviso de Inicio, o null para dejar el logotipo. */
    notice: HomeNotice?,
    onOpenNotice: (String) -> Unit,
) {
    val colors = CivicTheme.colors
    Box(Modifier.fillMaxWidth().height(TopBarHeight).topPlate(colors)) {
        Row(Modifier.align(Alignment.CenterStart).padding(start = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(TimeFormat.time(state.nowMs), color = colors.text, style = figureStyle(38.sp))
            Spacer(Modifier.width(18.dp))
            Text(TimeFormat.date(state.nowMs).replaceFirstChar { it.uppercase() }, color = colors.secondaryText, fontSize = 18.sp, maxLines = 1)
            state.snapshot.outsideTempC?.let { t ->
                Spacer(Modifier.width(18.dp))
                Text(UnitFormatter.temperature(t, state.preferences.units.temperature), color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (showModeSwitch) {
            DriveModeSwitch(sportOn, onSportChange, Modifier.align(Alignment.Center))
        } else if (notice != null) {
            NoticePlate(notice, onOpenNotice, Modifier.align(Alignment.Center).width(372.dp))
        } else {
            Logo(Modifier.align(Alignment.Center))
        }
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            ConnectionIndicator(state, onOpenObd)
            Spacer(Modifier.width(6.dp))
            SystemIcon(if (state.system.bluetoothOn) Icons.Outlined.Bluetooth else Icons.Outlined.BluetoothDisabled, state.system.bluetoothOn, "Bluetooth")
            SystemIcon(if (state.system.wifiConnected) Icons.Outlined.Wifi else Icons.Outlined.WifiOff, state.system.wifiConnected, "WiFi")
            NotificationCenter(state)
        }
    }
}

@Composable
private fun Logo(modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    val style = figureStyle(38.sp).copy(fontStyle = FontStyle.Italic, letterSpacing = 4.sp)
    Row(modifier) {
        Text("CIVIC", color = colors.text, style = style)
        Spacer(Modifier.width(12.dp))
        Text("OS", color = colors.primary, style = style)
    }
}

/** Interruptor de dos posiciones: Confort y Sport. */
@Composable
fun DriveModeSwitch(sportOn: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(50)).background(colors.card).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DriveModeOption("Confort", selected = !sportOn, fill = colors.primary) { onChange(false) }
        DriveModeOption("Sport", selected = sportOn, fill = CivicPalette.ChampionshipWhite) { onChange(true) }
    }
}

@Composable
private fun DriveModeOption(label: String, selected: Boolean, fill: Color, onClick: () -> Unit) {
    val colors = CivicTheme.colors
    val isSport = label == "Sport"
    Box(
        Modifier
            .fillMaxHeight()
            .widthIn(min = 124.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) fill else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = when {
                selected && isSport -> CivicPalette.SportRed
                selected -> contentOn(fill)
                else -> colors.text
            },
            fontSize = 19.sp, fontWeight = FontWeight.Bold, fontStyle = if (isSport) FontStyle.Italic else FontStyle.Normal,
        )
    }
}

/** Un solo indicador: dice si el auto está hablando con la app y lleva a la conexión. */
@Composable
private fun ConnectionIndicator(state: VehicleUiState, onClick: () -> Unit) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val (label, color) = when {
        s.source.isSimulated -> "DATOS SIMULADOS" to colors.warning
        // También al reconectar: los últimos valores siguen en pantalla.
        s.source.isReal && state.isStale -> "DATOS OBSOLETOS" to colors.danger
        state.connection is ConnectionState.Connected -> "Auto conectado" to colors.success
        state.connection is ConnectionState.Connecting || state.connection is ConnectionState.Initializing ->
            "Conectando con el auto" to colors.accent
        state.connection is ConnectionState.Reconnecting -> "Buscando el auto" to colors.warning
        state.connection is ConnectionState.Failed -> "No se pudo conectar" to colors.danger
        else -> "Sin conexión" to colors.secondaryText
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color, size = 11.dp)
        Spacer(Modifier.width(9.dp))
        Text(label, color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun SystemIcon(icon: ImageVector, active: Boolean, description: String) {
    val colors = CivicTheme.colors
    Icon(
        icon, contentDescription = description,
        tint = if (active) colors.text else colors.secondaryText.copy(alpha = 0.45f),
        modifier = Modifier.padding(horizontal = 7.dp).size(26.dp),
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
                modifier = Modifier.size(28.dp),
            )
            if (count > 0) {
                Box(Modifier.clip(CircleShape).background(colors.warning).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("$count", color = contentOn(colors.warning), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.widthIn(min = 340.dp), containerColor = colors.cardElevated) {
            if (state.warnings.isEmpty()) {
                DropdownMenuItem(text = { Text("Todo en orden", color = colors.text, fontSize = 20.sp) }, onClick = { open = false })
            } else {
                state.warnings.forEach { w ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatusDot(colors.warning, size = 10.dp)
                                Text(w.label + if (state.snapshot.source.isSimulated) " (simulado)" else "", color = colors.text, fontSize = 20.sp)
                            }
                        },
                        onClick = { open = false },
                    )
                }
            }
        }
    }
}
