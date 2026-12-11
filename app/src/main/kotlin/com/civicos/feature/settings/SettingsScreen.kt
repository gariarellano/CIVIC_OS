package com.civicos.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.BuildConfig
import com.civicos.core.datastore.DataSourceMode
import com.civicos.core.datastore.ThemeMode
import com.civicos.core.datastore.UserPreferences
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.OptionSelector
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.SettingRow
import com.civicos.core.designsystem.SwitchRow
import com.civicos.core.model.DistanceUnit
import com.civicos.core.model.PressureUnit
import com.civicos.core.model.SpeedUnit
import com.civicos.core.model.TemperatureUnit
import com.civicos.feature.maintenance.MaintenanceViewModel
import com.civicos.feature.maintenance.OdometerDialog
import com.civicos.feature.maintenance.formatKm

@Composable
fun SettingsScreen(
    launcher: com.civicos.launcher.LauncherViewModel,
    onOpenObd: () -> Unit,
    onOpenDeveloper: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    maintenance: MaintenanceViewModel = hiltViewModel(),
) {
    val colors = CivicTheme.colors
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val units = prefs.units
    val odometer by maintenance.odometer.collectAsStateWithLifecycle()
    var editOdometer by remember { mutableStateOf(false) }
    if (editOdometer) OdometerDialog(odometer.km, onSave = maintenance::setOdometer, onDismiss = { editOdometer = false })

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Launcher y aplicaciones")
            SettingRow(
                "Usar Civic OS como pantalla de inicio",
                subtitle = "Elige Civic OS como app de inicio predeterminada del estéreo",
            ) { CivicButton("Elegir", onClick = launcher::openHomeSettings, icon = Icons.Outlined.Home) }
            SettingRow(
                "Música en la pantalla de inicio",
                subtitle = "Requiere acceso a notificaciones para leer la canción actual",
            ) { CivicButton("Permitir", onClick = launcher::openMediaPermission, icon = Icons.Outlined.MusicNote, outlined = true) }
            SettingRow(
                "Accesos del dock",
                subtitle = "Mantén presionado un acceso del dock para cambiar su app. Aquí puedes borrar todas las elecciones.",
            ) { CivicButton("Restablecer", onClick = launcher::resetDockChoices, icon = Icons.Outlined.RestartAlt, outlined = true) }
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Unidades")
            SettingRow("Velocidad") {
                OptionSelector(SpeedUnit.entries, units.speed, { it.symbol }, viewModel::setSpeedUnit)
            }
            SettingRow("Temperatura") {
                OptionSelector(TemperatureUnit.entries, units.temperature, { it.symbol }, viewModel::setTemperatureUnit)
            }
            SettingRow("Presión de neumáticos") {
                OptionSelector(PressureUnit.entries, units.pressure, { it.symbol }, viewModel::setPressureUnit)
            }
            SettingRow("Distancia") {
                OptionSelector(DistanceUnit.entries, units.distance, { it.symbol }, viewModel::setDistanceUnit)
            }
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Apariencia")
            SettingRow("Tema", subtitle = "Modo nocturno (oscuro) o diurno (claro)") {
                OptionSelector(ThemeMode.entries, prefs.themeMode, { it.label }, viewModel::setThemeMode)
            }
            SwitchRow(
                "Animaciones", prefs.animationsEnabled, viewModel::setAnimationsEnabled,
                subtitle = "Luces, brillo del auto, agujas y transiciones. Apágalas si el estéreo se siente lento.",
            )
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Fuente de datos")
            SettingRow(
                "Origen de los datos del vehículo",
                subtitle = "Los datos simulados se identifican siempre con la etiqueta DATOS SIMULADOS",
            ) {
                OptionSelector(DataSourceMode.entries, prefs.dataSourceMode, { it.label }, viewModel::setDataSourceMode)
            }
            if (prefs.dataSourceMode == DataSourceMode.OBD_BLUETOOTH && prefs.obdAdapterAddress == null) {
                Text("Seleccione un adaptador en Conexión OBD2.", color = colors.warning, style = MaterialTheme.typography.bodyMedium)
            }
            SettingRow("Frecuencia de consulta OBD2", subtitle = "RPM y velocidad; los demás PIDs se consultan con menor frecuencia") {
                OptionSelector(UserPreferences.POLL_OPTIONS_MS, prefs.obdFastPollMs, { "$it ms" }, viewModel::setFastPoll)
            }
            SwitchRow("Reconexión automática", prefs.obdAutoReconnect, viewModel::setAutoReconnect, subtitle = "Reintenta con espera creciente hasta 30 s")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CivicButton("Conexión OBD2", onClick = onOpenObd, icon = Icons.Outlined.Bluetooth)
                CivicButton("Simulador / desarrollador", onClick = onOpenDeveloper, icon = Icons.Outlined.DeveloperMode, outlined = true)
            }
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Auto")
            SettingRow("Tanque lleno", subtitle = "Para calcular los litros y la autonomía a partir del nivel de gasolina") {
                OptionSelector(UserPreferences.TANK_OPTIONS, prefs.tankLiters, { "${it.toInt()} L" }, viewModel::setTankLiters)
            }
            SettingRow(
                "Kilometraje del tablero",
                subtitle = (odometer.km?.let { "Actual: ${formatKm(it)}. " } ?: "Sin capturar. ") +
                    "Se suman los km de los viajes con el OBD2; corrígelo si no coincide con el tablero.",
            ) { CivicButton(if (odometer.km == null) "Capturar" else "Corregir", onClick = { editOdometer = true }, icon = Icons.Outlined.Speed) }
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Alertas")
            SettingRow("Voltaje bajo con motor apagado", subtitle = "Con el motor encendido se considera la carga variable de Honda") {
                OptionSelector(UserPreferences.LOW_VOLTAGE_OPTIONS, prefs.lowVoltageAlert, { "$it V" }, viewModel::setLowVoltageAlert)
            }
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Acerca de")
            Text("Civic OS ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = colors.text)
            Text("Honda Civic LX 2013 · 1.8 L R18Z1 · Automático 5 velocidades", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
            Spacer(Modifier.height(6.dp))
            Text(
                "Pendiente: cámaras, asistente CIVIC AI, automatizaciones, MQTT y servidor remoto, investigación CAN Bus. Consulte ROADMAP.md.",
                style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
            )
        }
    }
}
