package com.civicos.feature.settings

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.civicos.autostart.Autostart
import kotlinx.coroutines.delay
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
import androidx.compose.material.icons.outlined.Science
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
    onOpenHondaLab: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    maintenance: MaintenanceViewModel = hiltViewModel(),
) {
    val colors = CivicTheme.colors
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val units = prefs.units
    val odometer by maintenance.odometer.collectAsStateWithLifecycle()
    var editOdometer by remember { mutableStateOf(false) }
    if (editOdometer) OdometerDialog(odometer.km, onSave = maintenance::setOdometer, onDismiss = { editOdometer = false })
    val context = LocalContext.current
    var isHome by remember { mutableStateOf(isDefaultHome(context)) }
    var canOverlay by remember { mutableStateOf(Autostart.canOpenFromBackground(context)) }
    // Se revisa seguido porque el usuario cambia esto en los ajustes de Android y regresa.
    LaunchedEffect(Unit) {
        while (true) {
            isHome = isDefaultHome(context)
            canOverlay = Autostart.canOpenFromBackground(context)
            delay(2_000)
        }
    }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isHome = isDefaultHome(context) }
    val chooseHome: () -> Unit = {
        val roleIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)
                ?.takeIf { it.isRoleAvailable(RoleManager.ROLE_HOME) && !it.isRoleHeld(RoleManager.ROLE_HOME) }
                ?.createRequestRoleIntent(RoleManager.ROLE_HOME)
        } else null
        if (roleIntent == null || runCatching { roleLauncher.launch(roleIntent) }.isFailure) launcher.openHomeSettings()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Launcher y aplicaciones")
            SettingRow(
                "Usar Civic OS como pantalla de inicio",
                subtitle = if (isHome) "Listo: Civic OS es la pantalla de inicio del estéreo"
                else "Recomendado: así se abre solo al encender y con el botón de inicio",
            ) { CivicButton(if (isHome) "Cambiar" else "Elegir", onClick = chooseHome, icon = Icons.Outlined.Home, outlined = isHome) }
            SwitchRow(
                "Abrir Civic OS al encender el estéreo", prefs.autostartOnBoot, viewModel::setAutostart,
                subtitle = "Al arrancar el estéreo o al prender la pantalla con la llave",
            )
            if (prefs.autostartOnBoot && !canOverlay) {
                SettingRow(
                    "Falta un permiso para abrirse solo",
                    subtitle = "En la lista, activa «Mostrar sobre otras apps» para Civic OS",
                ) {
                    CivicButton("Permitir", onClick = {
                        runCatching { context.startActivity(Autostart.overlaySettingsIntent(context)) }
                    }, icon = Icons.Outlined.PowerSettingsNew)
                }
            }
            SettingRow(
                "Música en la pantalla de inicio",
                subtitle = "Requiere acceso a notificaciones para leer la canción actual",
            ) { CivicButton("Permitir", onClick = launcher::openMediaPermission, icon = Icons.Outlined.MusicNote, outlined = true) }
            SettingRow(
                "Apps favoritas",
                subtitle = "Mantén presionado un favorito en Inicio para cambiar su app. Aquí puedes borrar todas las elecciones.",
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
            CivicButton("Conexión OBD2", onClick = onOpenObd, icon = Icons.Outlined.Bluetooth)
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Modo técnico")
            Text(
                "Herramientas para investigar el auto. No hacen falta para el uso diario.",
                style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CivicButton("Laboratorio Honda", onClick = onOpenHondaLab, icon = Icons.Outlined.Science, outlined = true)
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

/** true si Civic OS es la app de inicio predeterminada del estéreo. */
private fun isDefaultHome(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val info = runCatching { context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrNull()
    return info?.activityInfo?.packageName == context.packageName
}
