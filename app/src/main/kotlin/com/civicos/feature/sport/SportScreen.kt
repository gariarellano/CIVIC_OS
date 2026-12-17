package com.civicos.feature.sport

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.datastore.UserPreferences
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.OptionSelector
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.designsystem.SwitchRow
import com.civicos.feature.shell.VehicleUiState
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun SportScreen(state: VehicleUiState, viewModel: SportViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val prefs = state.preferences

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // Manómetro grande.
        CivicCard(Modifier.weight(1.25f).fillMaxHeight(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Turbo", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StatusPill("SIMULADO", colors.warning)
                if (ui.source.isSimulated) {
                    Spacer(Modifier.width(6.dp))
                    StatusPill("DATOS SIMULADOS", colors.warning)
                }
            }
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                BoostGauge(ui.output.boostPsi, ui.maxBoostPsi, ui.output.active, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.width(150.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Readout("RPM", if (ui.output.active) "%,d".format(Locale.US, ui.output.smoothedRpm.roundToInt()) else "N/D")
                    Readout("Acelerador", if (ui.output.active) "${(ui.output.pedal * 100).roundToInt()} %" else "N/D")
                    Readout("Pico", "%+.1f psi".format(Locale.US, ui.peakBoostPsi))
                    Readout("Blow-offs", "${ui.blowOffCount}")
                }
            }
        }

        // Controles.
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CivicCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                SwitchRow(
                    "Sonido de turbo", prefs.sportSoundEnabled, viewModel::setSoundEnabled,
                    subtitle = "Silbido y blow-off encima de tu música",
                )
                var volume by remember(prefs.sportVolume) { mutableFloatStateOf(prefs.sportVolume.toFloat()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Volumen", color = colors.text, fontSize = 17.sp, modifier = Modifier.width(92.dp))
                    Slider(
                        value = volume, onValueChange = { volume = it }, onValueChangeFinished = { viewModel.setVolume(volume) },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = colors.primary, activeTrackColor = colors.primary),
                    )
                    Text("${(volume * 100).roundToInt()} %", color = colors.text, fontSize = 17.sp, modifier = Modifier.padding(start = 8.dp).width(56.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("Presión máxima", color = colors.secondaryText, fontSize = 15.sp)
                Spacer(Modifier.height(6.dp))
                OptionSelector(
                    options = UserPreferences.BOOST_OPTIONS, selected = prefs.sportMaxBoostPsi,
                    label = { "${it.roundToInt()} psi" }, onSelect = viewModel::setMaxBoost,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CivicButton("Probar pssh", onClick = viewModel::testBlowOff, icon = Icons.Outlined.Air, modifier = Modifier.weight(1f))
                    CivicButton("Pico", onClick = viewModel::resetPeak, icon = Icons.Outlined.RestartAlt, outlined = true)
                }
            }
            CivicCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                SectionTitle("Mis sonidos")
                Spacer(Modifier.height(6.dp))
                SoundRow("Silbido", prefs.sportWhistleUri != null && ui.customWhistle) { viewModel.setCustomSound(true, it) }
                SoundRow("Blow-off", prefs.sportBlowOffUri != null && ui.customBlowOff) { viewModel.setCustomSound(false, it) }
                Text(
                    ui.soundError ?: "Puedes cargar un mp3 o wav de turbo que bajes (por ejemplo de freesound.org con licencia CC0).",
                    color = if (ui.soundError != null) colors.warning else colors.secondaryText, fontSize = 14.sp,
                )
            }
            InfoBanner(
                "Sólo es sonido: tu motor sigue igual y la presión es simulada con las RPM y el acelerador.",
                colors.warning, Icons.Outlined.WarningAmber,
            )
        }
    }
}

@Composable
private fun SoundRow(label: String, custom: Boolean, onPick: (String?) -> Unit) {
    val colors = CivicTheme.colors
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            onPick(uri.toString())
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(if (custom) "Tu sonido" else "El de Civic OS", color = if (custom) colors.success else colors.secondaryText, fontSize = 14.sp)
        }
        if (custom) {
            CivicButton("Quitar", onClick = { onPick(null) }, outlined = true)
            Spacer(Modifier.width(8.dp))
        }
        CivicButton("Elegir", onClick = { picker.launch(arrayOf("audio/*")) }, icon = Icons.Outlined.FolderOpen, outlined = true)
    }
}

@Composable
private fun Readout(label: String, value: String) {
    val colors = CivicTheme.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.cardElevated).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(label, color = colors.secondaryText, fontSize = 13.sp, maxLines = 1)
        Text(value, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Manómetro de 270°: vacío en azul, presión en rojo; número grande al centro. */
@Composable
private fun BoostGauge(psi: Double, maxPsi: Double, active: Boolean, modifier: Modifier) {
    val colors = CivicTheme.colors
    val minPsi = -10.0
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxHeight().aspectRatio(1f).padding(6.dp)) {
            val stroke = size.minDimension * 0.075f
            val inset = stroke / 2 + 4f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val start = 135f
            val sweep = 270f
            fun angleOf(v: Double) = start + sweep * ((v - minPsi) / (maxPsi - minPsi)).toFloat().coerceIn(0f, 1f)
            drawArc(colors.outline, start, sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            val zero = angleOf(0.0)
            if (active) {
                val a = angleOf(psi)
                if (psi >= 0) {
                    drawArc(
                        Brush.sweepGradient(listOf(Color(0xFFFF7A1A), colors.primary, Color(0xFFFF7A1A))),
                        zero, a - zero, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                } else {
                    drawArc(colors.accent, a, zero - a, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            // Marcas cada 2 psi; la del 0 más larga.
            val r = arcSize.width / 2
            val c = center
            var v = minPsi
            while (v <= maxPsi + 0.01) {
                val ang = Math.toRadians(angleOf(v).toDouble())
                val major = v == 0.0
                val outer = r - stroke * 0.9f
                val inner = outer - if (major) stroke * 1.2f else stroke * 0.55f
                drawLine(
                    if (major) colors.text else colors.secondaryText,
                    Offset(c.x + (cos(ang) * inner).toFloat(), c.y + (sin(ang) * inner).toFloat()),
                    Offset(c.x + (cos(ang) * outer).toFloat(), c.y + (sin(ang) * outer).toFloat()),
                    strokeWidth = if (major) 4f else 2f,
                )
                v += 2.0
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (active) "%+.1f".format(Locale.US, psi) else "N/D",
                color = when {
                    !active -> colors.secondaryText
                    psi >= 0.5 -> colors.primary
                    else -> colors.text
                },
                fontSize = 58.sp, fontWeight = FontWeight.Bold,
            )
            Text(if (active) (if (psi >= 0) "psi de presión" else "psi de vacío") else "Sin RPM", color = colors.secondaryText, fontSize = 16.sp)
        }
    }
}
