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
import androidx.compose.material.icons.outlined.Tune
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
import com.civicos.core.model.MaintenanceItem
import com.civicos.core.model.MaintenanceLevel
import com.civicos.core.model.MaintenanceRecord
import com.civicos.core.model.MaintenanceStatus
import com.civicos.feature.shell.VehicleUiState
import java.util.Locale

@Composable
fun MaintenanceScreen(state: VehicleUiState, viewModel: MaintenanceViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val odometer by viewModel.odometer.collectAsStateWithLifecycle()
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()

    var editOdometer by remember { mutableStateOf(false) }
    var doneFor by remember { mutableStateOf<MaintenanceItem?>(null) }
    var intervalFor by remember { mutableStateOf<MaintenanceStatus?>(null) }
    var deleteRecord by remember { mutableStateOf<MaintenanceRecord?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Kilometraje
        CivicCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Speed, null, tint = colors.primary, modifier = Modifier.padding(end = 14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Kilometraje", color = colors.secondaryText, fontSize = 16.sp)
                    Text(
                        odometer.km?.let { formatKm(it) } ?: "Sin capturar",
                        color = if (odometer.km == null) colors.secondaryText else colors.text,
                        fontSize = 34.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (odometer.km == null) "Captura los km del tablero para que los avisos cuenten por kilometraje."
                        else "Suma los km de cada viaje con el OBD2. Si el adaptador se desconecta, esos km no se cuentan: corrígelo cuando no coincida con el tablero.",
                        color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium,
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
                "Intervalos sugeridos para tu Civic 2013. Toca \"Intervalo\" para cambiarlos y \"Hecho\" cuando hagas el servicio.",
                color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium,
            )
            statuses.forEachIndexed { index, status ->
                if (index > 0) HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
                ServiceRow(status, onDone = { doneFor = status.item }, onInterval = { intervalFor = status })
            }
        }

        // Historial
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Historial de servicios")
            if (records.isEmpty()) {
                Text("Todavía no hay servicios registrados.", color = colors.secondaryText, style = MaterialTheme.typography.bodyLarge)
            } else {
                val total = records.mapNotNull { it.cost }.sum()
                if (total > 0) {
                    Text("Total gastado: ${money(total)}", color = colors.text, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                }
                records.forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.item.label, color = colors.text, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOfNotNull(formatDay(r.dateMs), r.odometerKm?.let { formatKm(it) }, r.cost?.let { money(it) }, r.shop)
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
        DoneDialog(item, odometer.km, onSave = { date, km, cost, shop -> viewModel.markDone(item, date, km, cost, shop) }, onDismiss = { doneFor = null })
    }
    intervalFor?.let { s ->
        IntervalDialog(
            s.item, s.interval,
            onSave = { km, months -> viewModel.setInterval(s.item, km, months) },
            onReset = { viewModel.resetInterval(s.item) },
            onDismiss = { intervalFor = null },
        )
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
private fun ServiceRow(status: MaintenanceStatus, onDone: () -> Unit, onInterval: () -> Unit) {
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
                    .joinToString(" o ") + " · " +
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
        CivicButton("Intervalo", onClick = onInterval, icon = Icons.Outlined.Tune, outlined = true, color = colors.secondaryText)
        Spacer(Modifier.width(8.dp))
        CivicButton("Hecho", onClick = onDone, icon = Icons.Outlined.CheckCircle, color = colors.success)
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

internal fun money(v: Double): String = String.format(Locale.US, "$%,.0f", v)
