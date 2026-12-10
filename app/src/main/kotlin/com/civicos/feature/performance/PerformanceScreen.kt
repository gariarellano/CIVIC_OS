package com.civicos.feature.performance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.common.TimeFormat
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.DataSourceBadge
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.model.AccelerationTimer
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.shell.VehicleUiState
import java.util.Locale

@Composable
fun PerformanceScreen(state: VehicleUiState, viewModel: PerformanceViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val units = state.preferences.units

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InfoBanner(
            "Úsalo sólo en un lugar seguro y cerrado al tráfico. Civic OS sólo mide con la velocidad que reporta la computadora; no controla el auto.",
            colors.warning, Icons.Outlined.WarningAmber,
        )
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CivicCard(Modifier.weight(1.6f).fillMaxHeight()) {
                SectionTitle(ui.targetLabel) { DataSourceBadge(state.snapshot.source, state.isStale) }
                Spacer(Modifier.height(8.dp))
                val (big, caption, color) = when (val t = ui.timerState) {
                    AccelerationTimer.State.WaitingForStop -> Triple("--.--", "Detén el auto por completo para armar el cronómetro", colors.secondaryText)
                    AccelerationTimer.State.Ready -> Triple("0.00", "Listo: el tiempo empieza al moverte", colors.success)
                    is AccelerationTimer.State.Running -> Triple(seconds(t.elapsedMs), "Midiendo…", colors.text)
                    is AccelerationTimer.State.Finished -> Triple(seconds(t.elapsedMs), "Precisión aproximada ±${seconds(t.uncertaintyMs)} s (depende del adaptador)", colors.primary)
                    is AccelerationTimer.State.Aborted -> Triple("--.--", "Medición cancelada: ${t.reason}", colors.warning)
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(big, color = color, fontSize = 110.sp, fontWeight = FontWeight.Black)
                    Text(" s", color = colors.secondaryText, fontSize = 32.sp, modifier = Modifier.padding(bottom = 22.dp))
                }
                Text(caption, style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Velocidad: ${UnitFormatter.speed(state.snapshot.speedKmh, units.speed)} ${units.speed.symbol}",
                        style = MaterialTheme.typography.titleMedium, color = colors.text, modifier = Modifier.weight(1f),
                    )
                    CivicButton("Reiniciar", onClick = viewModel::reset, icon = Icons.Outlined.RestartAlt, outlined = true)
                }
            }
            CivicCard(Modifier.weight(1f).fillMaxHeight()) {
                SectionTitle("Mediciones de esta sesión")
                Spacer(Modifier.height(8.dp))
                if (ui.history.isEmpty()) {
                    Text("Aún no hay mediciones.", style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText)
                }
                ui.history.forEach { run ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${seconds(run.elapsedMs)} s", color = colors.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                            Text("${run.targetLabel} · ${TimeFormat.time(run.atMs)}", color = colors.secondaryText, fontSize = 15.sp)
                        }
                        if (run.source.isSimulated) StatusPill("SIMULADO", colors.warning)
                    }
                }
            }
        }
    }
}

private fun seconds(ms: Long): String = String.format(Locale.US, "%.2f", ms / 1000.0)
