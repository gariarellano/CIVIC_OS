package com.civicos.feature.settings

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.BuildConfig
import com.civicos.autostart.Autostart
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
import com.civicos.core.model.SpeedUnit
import com.civicos.core.model.TemperatureUnit
import com.civicos.feature.maintenance.MaintenanceViewModel
import com.civicos.feature.maintenance.OdometerDialog
import com.civicos.feature.maintenance.formatKm
import kotlinx.coroutines.delay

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
            SectionTitle("Inicio y aplicaciones")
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
            SectionTitle("Conexión con el auto")
            SettingRow(
                "Escáner OBD2",
                subtitle = if (prefs.obdAdapterAddress == null) "Todavía no eliges un escáner" else "Guardado: ${prefs.obdAdapterName ?: "sin nombre"}",
            ) { CivicButton(if (prefs.obdAdapterAddress == null) "Conectar" else "Ver conexión", onClick = onOpenObd, icon = Icons.Outlined.Bluetooth) }
            SwitchRow("Reconectar solo", prefs.obdAutoReconnect, viewModel::setAutoReconnect, subtitle = "Vuelve a buscar el auto si se corta la conexión")
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Auto")
            SettingRow("Tanque lleno", subtitle = "Para calcular los litros y la autonomía a partir del nivel de gasolina") {
                OptionSelector(UserPreferences.TANK_OPTIONS, prefs.tankLiters, { "${it.toInt()} L" }, viewModel::setTankLiters)
            }
            SettingRow(
                "Kilometraje del tablero",
                subtitle = (odometer.km?.let { "Aproximado: ${formatKm(it)}. " } ?: "Sin capturar. ") +
                    if (odometer.needsConfirmation) "El contador del auto se reinició: escribe otra vez los km del tablero." else "Se suma solo con el contador del auto.",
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
            Text("Honda Civic LX 2013, 1.8 L, automático de 5 velocidades", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SwitchRow(
                "Modo técnico", prefs.technicalMode, viewModel::setTechnicalMode,
                subtitle = "Herramientas para investigar el auto. No hacen falta para el uso diario.",
            )
            if (prefs.technicalMode) {
                SettingRow("Origen de los datos", subtitle = "El simulador siempre muestra la etiqueta DATOS SIMULADOS") {
                    OptionSelector(DataSourceMode.entries, prefs.dataSourceMode, { it.label }, viewModel::setDataSourceMode)
                }
                SettingRow("Frecuencia de consulta", subtitle = "RPM y velocidad; lo demás se consulta menos seguido") {
                    OptionSelector(UserPreferences.POLL_OPTIONS_MS, prefs.obdFastPollMs, { "$it ms" }, viewModel::setFastPoll)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CivicButton("Laboratorio Honda", onClick = onOpenHondaLab, icon = Icons.Outlined.Science, outlined = true)
                    CivicButton("Control del simulador", onClick = onOpenDeveloper, icon = Icons.Outlined.DeveloperMode, outlined = true)
                }
            }
        }
    }
}

/** true si Civic OS es la app de inicio predeterminada del estéreo. */
private fun isDefaultHome(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val info = runCatching { context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrNull()
    return info?.activityInfo?.packageName == context.packageName
}
