package com.civicos.feature.sport

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RestartAlt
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.datastore.UserPreferences
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.OptionSelector
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.designsystem.SweepArch
import com.civicos.core.designsystem.SwitchRow
import com.civicos.core.designsystem.figureStyle
import com.civicos.feature.shell.VehicleUiState
import java.util.Locale
import kotlin.math.roundToInt

/** Turbo simulado: el arco manda y los controles de sonido quedan a la derecha. */
@Composable
fun SportScreen(state: VehicleUiState, viewModel: SportViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val out = ui.output
    val max = ui.maxBoostPsi
    fun at(psi: Double) = ((psi - MIN_PSI) / (max - MIN_PSI)).toFloat().coerceIn(0f, 1f)

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val step = if (max > 10) 5 else 3
                val marks = remember(max) {
                    listOf(MIN_PSI to "−10", MIN_PSI / 2 to "−5").plus((0..max.toInt() step step).map { it.toDouble() to "$it" })
                        .map { (psi, text) -> at(psi) to text }
                }
                SweepArch(
                    fraction = if (out.active) at(out.boostPsi) else null,
                    marks = marks, zero = at(0.0), hotFrom = at(max * 0.8),
                    modifier = Modifier.fillMaxSize(),
                )
                Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (out.active) "%.1f".format(Locale.US, out.boostPsi).replace('-', '−') else "N/D",
                        color = if (out.active && out.boostPsi >= 0) colors.text else colors.secondaryText,
                        style = figureStyle(if (out.active) 176.sp else 96.sp), maxLines = 1,
                    )
                    Text(
                        when {
                            !out.active -> "Enciende el motor para sentir el turbo"
                            out.boostPsi >= 0 -> "psi de presión"
                            else -> "psi de vacío"
                        },
                        color = colors.secondaryText, fontSize = 20.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    StatusPill(if (ui.source.isSimulated) "DATOS SIMULADOS" else "Turbo simulado", colors.warning)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth()) {
                Readout("RPM", if (out.active) "%,d".format(Locale.US, out.smoothedRpm.roundToInt()) else "N/D")
                Readout("Acelerador", if (out.active) "${(out.pedal * 100).roundToInt()} %" else "N/D")
                Readout("Pico", "%.1f psi".format(Locale.US, ui.peakBoostPsi))
                Readout("Descargas", "${ui.blowOffCount}")
            }
        }

        Column(
            Modifier.width(390.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CivicCard(Modifier.fillMaxWidth()) {
                SwitchRow(
                    "Sonido de turbo", prefs.sportSoundEnabled, viewModel::setSoundEnabled,
                    subtitle = "Suena encima de tu música",
                )
                var volume by remember(prefs.sportVolume) { mutableFloatStateOf(prefs.sportVolume.toFloat()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Volumen", color = colors.text, fontSize = 18.sp, modifier = Modifier.width(88.dp))
                    Slider(
                        value = volume, onValueChange = { volume = it }, onValueChangeFinished = { viewModel.setVolume(volume) },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = colors.primary, activeTrackColor = colors.primary, inactiveTrackColor = colors.outline),
                    )
                    Text("${(volume * 100).roundToInt()} %", color = colors.text, fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp).width(60.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text("Presión máxima", color = colors.secondaryText, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                OptionSelector(
                    options = UserPreferences.BOOST_OPTIONS, selected = prefs.sportMaxBoostPsi,
                    label = { "${it.roundToInt()} psi" }, onSelect = viewModel::setMaxBoost,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                CivicButton("Probar descarga", onClick = viewModel::testBlowOff, icon = Icons.Outlined.Air, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                CivicButton("Borrar pico", onClick = viewModel::resetPeak, icon = Icons.Outlined.RestartAlt, outlined = true, modifier = Modifier.fillMaxWidth())
            }
            CivicCard(Modifier.fillMaxWidth()) {
                SectionTitle("Tus sonidos")
                Spacer(Modifier.height(6.dp))
                SoundRow("Silbido", prefs.sportWhistleUri != null && ui.customWhistle) { viewModel.setCustomSound(true, it) }
                SoundRow("Descarga", prefs.sportBlowOffUri != null && ui.customBlowOff) { viewModel.setCustomSound(false, it) }
                Text(
                    ui.soundError ?: "Elige un mp3 o wav guardado en el estéreo.",
                    color = if (ui.soundError != null) colors.warning else colors.secondaryText, fontSize = 17.sp,
                )
            }
            Text(
                "Es sólo sonido: el motor no cambia. La presión se calcula con las RPM y el acelerador.",
                color = colors.secondaryText, fontSize = 17.sp,
            )
        }
    }
}

private const val MIN_PSI = -10.0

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
            Text(label, color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            Text(if (custom) "Tu sonido" else "El de Civic OS", color = if (custom) colors.success else colors.secondaryText, fontSize = 16.sp)
        }
        if (custom) {
            CivicButton("Quitar", onClick = { onPick(null) }, outlined = true)
            Spacer(Modifier.width(8.dp))
        }
        CivicButton("Elegir", onClick = { picker.launch(arrayOf("audio/*")) }, icon = Icons.Outlined.FolderOpen, outlined = true)
    }
}

@Composable
private fun RowScope.Readout(label: String, value: String) {
    Column(Modifier.weight(1f)) {
        Text(label, color = CivicTheme.colors.secondaryText, fontSize = 17.sp, maxLines = 1)
        Text(value, color = CivicTheme.colors.text, style = figureStyle(34.sp), maxLines = 1)
    }
}
