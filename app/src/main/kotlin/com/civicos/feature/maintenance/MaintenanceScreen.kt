package com.civicos.feature.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.LinearMeter
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.designsystem.figureStyle
import com.civicos.core.model.MaintenanceItem
import com.civicos.core.model.MaintenanceLevel
import com.civicos.core.model.MaintenanceRecord
import com.civicos.core.model.MaintenanceStatus
import com.civicos.feature.shell.VehicleUiState

@Composable
fun MaintenanceScreen(state: VehicleUiState, viewModel: MaintenanceViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val odometer by viewModel.odometer.collectAsStateWithLifecycle()
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()

    var editOdometer by remember { mutableStateOf(false) }
    var doneFor by remember { mutableStateOf<MaintenanceItem?>(null) }
    var deleteRecord by remember { mutableStateOf<MaintenanceRecord?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Kilometraje
        CivicCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Speed, null, tint = colors.primary, modifier = Modifier.padding(end = 14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Kilometraje", color = colors.secondaryText, fontSize = 16.sp)
                    Text(
                        odometer.km?.let { "Unos ${formatKm(it)}" } ?: "Sin capturar",
                        color = if (odometer.km == null) colors.secondaryText else colors.text,
                        style = figureStyle(38.sp),
                    )
                    Text(
                        when {
                            odometer.km == null -> "Captura los km del tablero para que los avisos cuenten por kilometraje."
                            odometer.needsConfirmation ->
                                "El contador del auto se reinició, por ejemplo al cambiar la batería o borrar códigos. Escribe otra vez los km del tablero."
                            else -> "Aproximado: a lo que capturaste le suma el contador del auto. Corrígelo cuando no coincida con el tablero."
                        },
                        color = if (odometer.needsConfirmation) colors.warning else colors.secondaryText, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.width(12.dp))
                CivicButton(if (odometer.km == null) "Capturar" else "Corregir", onClick = { editOdometer = true }, icon = Icons.Outlined.Edit)
            }
            if (state.snapshot.source.isSimulated) {
                Spacer(Modifier.height(8.dp))
                InfoBanner("Estás usando el simulador: los viajes simulados no suman km al kilometraje.", colors.warning, Icons.Outlined.Info)
            }
        }

        // Servicios
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Servicios")
            Text(
                "Toca \"Hecho\" cuando hagas el servicio. La barra va de verde a rojo conforme se acerca.",
                color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium,
            )
            statuses.forEachIndexed { index, status ->
                if (index > 0) HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
                ServiceRow(status, onDone = { doneFor = status.item })
            }
        }

        // Historial
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Historial de servicios")
            if (records.isEmpty()) {
                Text("Todavía no hay servicios registrados.", color = colors.secondaryText, style = MaterialTheme.typography.bodyLarge)
            } else {
                records.forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.item.label, color = colors.text, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOfNotNull(formatDay(r.dateMs), r.odometerKm?.let { formatKm(it) })
                                    .joinToString(" · "),
                                color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        IconButton(onClick = { deleteRecord = r }) {
                            Icon(Icons.Outlined.DeleteOutline, "Borrar registro", tint = colors.secondaryText)
                        }
                    }
                }
            }
        }
    }

    if (editOdometer) {
        OdometerDialog(odometer.km, onSave = viewModel::setOdometer, onDismiss = { editOdometer = false })
    }
    doneFor?.let { item ->
        DoneDialog(item, odometer.km, onSave = { date, km -> viewModel.markDone(item, date, km) }, onDismiss = { doneFor = null })
    }
    deleteRecord?.let { r ->
        AlertDialog(
            onDismissRequest = { deleteRecord = null },
            containerColor = colors.cardElevated,
            title = { Text("¿Borrar este registro?", color = colors.text) },
            text = { Text("${r.item.label} del ${formatDay(r.dateMs)}.", color = colors.text) },
            confirmButton = { CivicButton("Borrar", onClick = { viewModel.deleteRecord(r.id); deleteRecord = null }, color = colors.danger) },
            dismissButton = { CivicButton("Cancelar", onClick = { deleteRecord = null }, outlined = true, color = colors.secondaryText) },
        )
    }
}

@Composable
private fun ServiceRow(status: MaintenanceStatus, onDone: () -> Unit) {
    val colors = CivicTheme.colors
    val tint = levelColor(status.level)
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status.item.label, color = colors.text, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(10.dp))
                StatusPill(levelLabel(status.level), tint)
            }
            Text(
                "Cada " + listOfNotNull(status.interval.km?.let { formatKm(it.toDouble()) }, status.interval.months?.let { "$it meses" })
                    .joinToString(" o ") + ", " +
                    (status.last?.let { "último: ${formatDay(it.dateMs)}" + (it.odometerKm?.let { km -> " a ${formatKm(km)}" } ?: "") } ?: "sin registro"),
                color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium,
            )
            if (status.last != null) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearMeter(status.usedFraction?.toFloat()?.coerceIn(0f, 1f), tint, Modifier.weight(1f), height = 8.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(status.remainingText(), color = tint, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
            }
            status.severeReason?.let {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = colors.warning, modifier = Modifier.padding(end = 6.dp))
                    Text(it, color = colors.warning, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        CivicButton("Hecho", onClick = onDone, icon = Icons.Outlined.CheckCircle, outlined = true)
    }
}

@Composable
internal fun levelColor(level: MaintenanceLevel) = CivicTheme.colors.let {
    when (level) {
        MaintenanceLevel.OK -> it.success
        MaintenanceLevel.SOON -> it.warning
        MaintenanceLevel.DUE -> it.danger
        MaintenanceLevel.UNKNOWN -> it.secondaryText
    }
}

internal fun levelLabel(level: MaintenanceLevel) = when (level) {
    MaintenanceLevel.OK -> "Al día"
    MaintenanceLevel.SOON -> "Por vencer"
    MaintenanceLevel.DUE -> "Toca ya"
    MaintenanceLevel.UNKNOWN -> "Sin registro"
}
