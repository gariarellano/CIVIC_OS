package com.civicos.feature.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.model.MaintenanceInterval
import com.civicos.core.model.MaintenanceItem
import com.civicos.core.model.MaintenanceStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

private val esMx: Locale = Locale.forLanguageTag("es-MX")

internal fun formatDay(ms: Long): String = SimpleDateFormat("d MMM yyyy", esMx).format(Date(ms))

internal fun formatKm(km: Double?): String = km?.let { "${MaintenanceStatus.formatThousands(it.roundToLong())} km" } ?: "N/D"

/** Acepta "120,000", "120 000" o "120000.5". Devuelve null si no es un número válido. */
internal fun parseNumber(text: String): Double? =
    text.replace(",", "").replace(" ", "").trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it >= 0 }

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, suffix: String? = null, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(label) },
        suffix = { if (suffix != null) Text(suffix) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = fieldColors(),
        modifier = modifier,
        textStyle = MaterialTheme.typography.titleLarge.copy(color = colors.text),
    )
}

@Composable
private fun fieldColors() = CivicTheme.colors.let { c ->
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = c.text, unfocusedTextColor = c.text,
        focusedBorderColor = c.primary, unfocusedBorderColor = c.outline,
        focusedLabelColor = c.primary, unfocusedLabelColor = c.secondaryText,
        cursorColor = c.primary,
    )
}

/** Captura o corrección del kilometraje del tablero. */
@Composable
fun OdometerDialog(currentKm: Double?, onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    val colors = CivicTheme.colors
    var text by remember { mutableStateOf(currentKm?.roundToLong()?.toString() ?: "") }
    val km = parseNumber(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardElevated,
        icon = { Icon(Icons.Outlined.Speed, null, tint = colors.primary) },
        title = { Text("Kilometraje del tablero", color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Escribe los km que marca el odómetro. Desde aquí Civic OS suma los km de cada viaje con el OBD2.",
                    color = colors.secondaryText, style = MaterialTheme.typography.bodyLarge,
                )
                NumberField(text, { text = it }, "Kilometraje", "km", Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            CivicButton("Guardar", onClick = { km?.let(onSave); onDismiss() }, enabled = km != null && km < 2_000_000)
        },
        dismissButton = { CivicButton("Cancelar", onClick = onDismiss, outlined = true, color = colors.secondaryText) },
    )
}

/** Registrar un servicio hecho: fecha, km, costo y taller. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoneDialog(
    item: MaintenanceItem,
    currentKm: Double?,
    onSave: (dateMs: Long, km: Double?, cost: Double?, shop: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CivicTheme.colors
    var kmText by remember { mutableStateOf(currentKm?.roundToLong()?.toString() ?: "") }
    var costText by remember { mutableStateOf("") }
    var shop by remember { mutableStateOf("") }
    var dateMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pickDate by remember { mutableStateOf(false) }

    if (pickDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = utcMidnightOf(dateMs),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= System.currentTimeMillis()
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                CivicButton("Aceptar", onClick = {
                    pickerState.selectedDateMillis?.let { dateMs = localNoonFromUtc(it) }
                    pickDate = false
                })
            },
            dismissButton = { CivicButton("Cancelar", onClick = { pickDate = false }, outlined = true, color = colors.secondaryText) },
        ) { DatePicker(pickerState) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardElevated,
        icon = { Icon(Icons.Outlined.Build, null, tint = colors.success) },
        title = { Text("${item.label}: hecho", color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Fecha: ${formatDay(dateMs)}", color = colors.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    CivicButton("Cambiar", onClick = { pickDate = true }, icon = Icons.Outlined.CalendarMonth, outlined = true)
                }
                NumberField(kmText, { kmText = it }, "Kilometraje cuando se hizo", "km", Modifier.fillMaxWidth())
                Row {
                    NumberField(costText, { costText = it }, "Costo (opcional)", "$", Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    OutlinedTextField(
                        value = shop, onValueChange = { shop = it.take(60) }, label = { Text("Taller (opcional)") },
                        singleLine = true, colors = fieldColors(), modifier = Modifier.weight(1.4f),
                    )
                }
                Text(
                    "Si no sabes los km, deja el campo vacío: el aviso de este servicio se contará sólo por fecha.",
                    color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            CivicButton("Guardar", onClick = {
                onSave(dateMs, parseNumber(kmText), parseNumber(costText), shop)
                onDismiss()
            }, color = colors.success)
        },
        dismissButton = { CivicButton("Cancelar", onClick = onDismiss, outlined = true, color = colors.secondaryText) },
    )
}

/** Editar cada cuánto se hace un servicio. */
@Composable
fun IntervalDialog(
    item: MaintenanceItem,
    interval: MaintenanceInterval,
    onSave: (km: Int?, months: Int?) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CivicTheme.colors
    var kmText by remember { mutableStateOf(interval.km?.toString() ?: "") }
    var monthsText by remember { mutableStateOf(interval.months?.toString() ?: "") }
    val km = parseNumber(kmText)?.toInt()
    val months = parseNumber(monthsText)?.toInt()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardElevated,
        icon = { Icon(Icons.Outlined.Tune, null, tint = colors.primary) },
        title = { Text(item.label, color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Lo que llegue primero. Deja vacío un campo para no medir por ese criterio.",
                    color = colors.secondaryText, style = MaterialTheme.typography.bodyLarge,
                )
                Row {
                    NumberField(kmText, { kmText = it }, "Cada", "km", Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    NumberField(monthsText, { monthsText = it }, "o cada", "meses", Modifier.weight(1f))
                }
                val def = item.defaultInterval
                Text(
                    "Sugerido: " + listOfNotNull(def.km?.let { formatKm(it.toDouble()) }, def.months?.let { "$it meses" }).joinToString(" o ") +
                        ". ${item.hint}",
                    color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            CivicButton("Guardar", onClick = { onSave(km, months); onDismiss() }, enabled = (km ?: 0) > 0 || (months ?: 0) > 0)
        },
        dismissButton = {
            Row {
                CivicButton("Sugerido", onClick = { onReset(); onDismiss() }, outlined = true, color = colors.secondaryText)
                Spacer(Modifier.width(8.dp))
                CivicButton("Cancelar", onClick = onDismiss, outlined = true, color = colors.secondaryText)
            }
        },
    )
}

/** El DatePicker trabaja con medianoche UTC; lo convertimos a mediodía local para evitar saltos de día. */
private fun utcMidnightOf(localMs: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMs }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun localNoonFromUtc(utcMs: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
    return Calendar.getInstance().apply {
        clear()
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 12, 0)
    }.timeInMillis
}
