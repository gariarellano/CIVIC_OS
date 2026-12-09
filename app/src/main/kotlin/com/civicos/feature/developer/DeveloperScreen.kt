package com.civicos.feature.developer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.OptionSelector
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.designsystem.SwitchRow
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.GearPosition
import com.civicos.core.model.TirePosition
import com.civicos.feature.shell.VehicleUiState
import kotlin.math.roundToInt

/** Pantalla de desarrollador: control manual del simulador. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperScreen(state: VehicleUiState, viewModel: DeveloperViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val c by viewModel.controls.collectAsStateWithLifecycle()
    val simulatorActive = state.snapshot.source == DataSourceType.SIMULATOR

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Simulador · desarrollador", style = MaterialTheme.typography.titleLarge, color = colors.text, modifier = Modifier.weight(1f))
            StatusPill("DATOS SIMULADOS", colors.warning, icon = Icons.Outlined.Science)
            Spacer(Modifier.width(8.dp))
            CivicButton("Restablecer", onClick = viewModel::reset, icon = Icons.Outlined.RestartAlt, outlined = true)
        }
        if (!simulatorActive) {
            InfoBanner(
                "La fuente activa no es el simulador. Los cambios se aplicarán cuando seleccione \"Simulador\" en Configuración.",
                colors.primary, Icons.Outlined.Info,
            )
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Motor y conducción")
            SwitchRow("Motor encendido", c.engineOn, viewModel::setEngine)
            SwitchRow("Conducción automática de demostración", c.autoDrive, viewModel::setAutoDrive, subtitle = "Ciclo de 40 s: acelerar, crucero, frenar y alto")
            Text("Palanca", style = MaterialTheme.typography.titleMedium, color = colors.text)
            Spacer(Modifier.height(4.dp))
            OptionSelector(GearPosition.entries, c.gearSelector, { it.label }, viewModel::setGear)
            LabeledSlider("Acelerador", c.throttle.toFloat(), viewModel::setThrottle, "${(c.throttle * 100).roundToInt()} %")
            LabeledSlider("Freno", c.brake.toFloat(), viewModel::setBrake, "${(c.brake * 100).roundToInt()} %")
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Fallas simuladas")
            SwitchRow("Sobrecalentamiento", c.forceOverheat, viewModel::setOverheat)
            SwitchRow("Batería baja / sin carga", c.forceLowBattery, viewModel::setLowBattery)
            SwitchRow("Faros encendidos", c.headlightsOn, viewModel::setHeadlights)
            Text("Códigos DTC inyectados", style = MaterialTheme.typography.titleMedium, color = colors.text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeveloperViewModel.SAMPLE_DTCS.forEach { code ->
                    FilterChip(
                        selected = c.injectedDtcs.any { it.code == code },
                        onClick = { viewModel.toggleDtc(code) },
                        label = { Text(code) },
                    )
                }
            }
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Puertas")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(c.doors.frontLeftOpen, { viewModel.setDoors { it.copy(frontLeftOpen = !it.frontLeftOpen) } }, { Text("Delantera izq.") })
                FilterChip(c.doors.frontRightOpen, { viewModel.setDoors { it.copy(frontRightOpen = !it.frontRightOpen) } }, { Text("Delantera der.") })
                FilterChip(c.doors.rearLeftOpen, { viewModel.setDoors { it.copy(rearLeftOpen = !it.rearLeftOpen) } }, { Text("Trasera izq.") })
                FilterChip(c.doors.rearRightOpen, { viewModel.setDoors { it.copy(rearRightOpen = !it.rearRightOpen) } }, { Text("Trasera der.") })
                FilterChip(c.doors.trunkOpen, { viewModel.setDoors { it.copy(trunkOpen = !it.trunkOpen) } }, { Text("Cajuela") })
            }
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Combustible y ambiente")
            SwitchRow("Fijar nivel de combustible", c.fuelLevelOverride != null, { on -> viewModel.setFuelOverride(if (on) 50f else null) })
            c.fuelLevelOverride?.let { fuel ->
                LabeledSlider("Combustible", (fuel / 100).toFloat(), { viewModel.setFuelOverride(it * 100) }, "${fuel.roundToInt()} %")
            }
            LabeledSlider(
                "Temperatura exterior", ((c.outsideTempC + 10) / 55).toFloat(),
                { viewModel.setOutsideTemp(it * 55 - 10) }, "${c.outsideTempC.roundToInt()} °C",
            )
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Presión de neumáticos (PSI)")
            TirePosition.entries.forEach { pos ->
                val override = c.tirePressureOverridesPsi[pos]
                SwitchRow("${pos.label}: fijar presión", override != null, { on -> viewModel.setTirePressure(pos, if (on) 32f else null) })
                if (override != null) {
                    LabeledSlider(pos.shortLabel, ((override - 15) / 30).toFloat(), { viewModel.setTirePressure(pos, it * 30 + 15) }, "${"%.1f".format(override)} PSI")
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, onChange: (Float) -> Unit, valueText: String) {
    val colors = CivicTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.text, modifier = Modifier.width(170.dp))
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = colors.primary, activeTrackColor = colors.primary),
        )
        Text(valueText, style = MaterialTheme.typography.titleMedium, color = colors.text, modifier = Modifier.width(90.dp))
    }
}
