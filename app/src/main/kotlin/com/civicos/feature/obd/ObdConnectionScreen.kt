package com.civicos.feature.obd

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.common.TimeFormat
import com.civicos.core.datastore.DataSourceMode
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.feature.dashboard.connectionLabel
import com.civicos.feature.shell.VehicleUiState
import com.civicos.vehicle.bluetooth.BluetoothDeviceInfo
import com.civicos.vehicle.bluetooth.BluetoothPermissions
import com.civicos.vehicle.obd.ObdLogEntry
import com.civicos.vehicle.obd.WifiTcpTransport
import kotlinx.coroutines.delay

@Composable
fun ObdConnectionScreen(state: VehicleUiState, viewModel: ObdConnectionViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val context = LocalContext.current
    val bonded by viewModel.bonded.collectAsStateWithLifecycle()
    val discovered by viewModel.discovered.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val log by viewModel.log.collectAsStateWithLifecycle()
    val honda by viewModel.honda.collectAsStateWithLifecycle()
    val supportedPids by viewModel.supportedPids.collectAsStateWithLifecycle()
    var hasPermissions by remember { mutableStateOf(BluetoothPermissions.hasAll(context)) }
    var btEnabled by remember { mutableStateOf(viewModel.bluetoothEnabled) }
    val prefs = state.preferences
    val technical = prefs.technicalMode

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermissions = BluetoothPermissions.hasAll(context)
        viewModel.refreshBonded()
    }
    val enableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        btEnabled = viewModel.bluetoothEnabled
        viewModel.refreshBonded()
    }
    LaunchedEffect(hasPermissions) { if (hasPermissions) viewModel.refreshBonded() }
    val usbDevices by viewModel.usbDevices.collectAsStateWithLifecycle()
    // Revisa cada 2 s si se conectó o desconectó un escáner USB.
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshUsb()
            delay(2_000)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CivicCard(Modifier.weight(1.4f).fillMaxHeight()) {
                SectionTitle("Conexión con el auto")
                Spacer(Modifier.height(6.dp))
                Text(
                    if (prefs.dataSourceMode == DataSourceMode.SIMULATOR) "Estás viendo DATOS SIMULADOS" else connectionLabel(state.connection),
                    style = MaterialTheme.typography.titleMedium, color = colors.text,
                )
                Text(
                    prefs.obdAdapterAddress?.let { "Tu escáner: ${prefs.obdAdapterName ?: "sin nombre"}" + if (technical) " ($it)" else "" }
                        ?: "Todavía no eliges un escáner. Conéctalo al puerto bajo el volante y escógelo aquí abajo.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                )
                if (technical && supportedPids.isNotEmpty()) {
                    Text(
                        "PIDs soportados (${supportedPids.size}): " + supportedPids.sorted().joinToString(" ") { "%02X".format(it) },
                        style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (prefs.dataSourceMode == DataSourceMode.OBD_BLUETOOTH) {
                        CivicButton("Reconectar", onClick = viewModel::reconnect, icon = Icons.Outlined.Refresh, enabled = prefs.obdAdapterAddress != null)
                        CivicButton("Desconectar", onClick = viewModel::disconnect, icon = Icons.Outlined.LinkOff, outlined = true)
                    } else {
                        CivicButton("Usar mi auto", onClick = viewModel::useCar, icon = Icons.Outlined.Bluetooth)
                    }
                    if (technical) CivicButton(
                        "Usar simulador", onClick = viewModel::useSimulator, icon = Icons.Outlined.Science, outlined = true,
                        enabled = prefs.dataSourceMode != DataSourceMode.SIMULATOR,
                    )
                }
            }
            CivicCard(Modifier.weight(1f).fillMaxHeight()) {
                SectionTitle("Seguridad")
                Spacer(Modifier.height(6.dp))
                InfoBanner("Civic OS sólo lee. Lo único que puede borrar son los códigos de falla del motor, y sólo si tú lo pides con el motor apagado.", colors.success, Icons.Outlined.Security)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Empareja el adaptador desde el Bluetooth de Android (PIN 1234 o 0000) y desconéctalo si el auto va a estar apagado mucho tiempo.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                )
            }
        }

        if (state.isMovingWithRealData) {
            InfoBanner("Vehículo en movimiento: la búsqueda de dispositivos se habilita con el vehículo detenido.", colors.warning, Icons.Outlined.Info)
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Escáner por USB")
            Spacer(Modifier.height(8.dp))
            if (usbDevices.isEmpty()) {
                Text(
                    "No hay escáner USB conectado. Conéctalo al puerto USB del estéreo; si Android pregunta si abrir Civic OS, marca \"Usar de forma predeterminada\" y acepta.",
                    style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText,
                )
            }
            usbDevices.forEach { device ->
                val selected = prefs.obdAdapterAddress == device.address
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Usb, null, tint = colors.accent, modifier = Modifier.padding(end = 10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(device.label, style = MaterialTheme.typography.titleMedium, color = colors.text)
                        Text(
                            (if (technical) "Chip ${device.chip}, ${device.address.removePrefix("usb:")}. " else "") +
                                if (device.hasPermission) "Listo para usar" else "Android te pedirá permiso",
                            style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                        )
                    }
                    if (selected && prefs.dataSourceMode == DataSourceMode.OBD_BLUETOOTH) {
                        StatusPill("En uso", colors.success)
                    } else {
                        CivicButton("Usar este", onClick = { viewModel.selectUsb(device) }, icon = Icons.Outlined.Usb, enabled = !state.isMovingWithRealData)
                    }
                }
            }
        }

        WifiCard(
            savedAddress = prefs.obdAdapterAddress,
            inUse = prefs.dataSourceMode == DataSourceMode.OBD_BLUETOOTH,
            enabled = !state.isMovingWithRealData,
            technical = technical,
            onConnect = viewModel::selectWifi,
        )

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Adaptadores Bluetooth") {
                if (scanning) CircularProgressIndicator(Modifier.padding(end = 8.dp).width(20.dp).height(20.dp), color = colors.primary, strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(8.dp))
            when {
                !viewModel.bluetoothSupported -> Text("Este equipo no tiene Bluetooth.", color = colors.danger)
                !hasPermissions -> {
                    Text("Civic OS necesita permiso de Bluetooth para buscar y conectar el adaptador.", color = colors.text)
                    Spacer(Modifier.height(8.dp))
                    CivicButton("Conceder permisos", onClick = { permissionLauncher.launch(BluetoothPermissions.required) }, icon = Icons.Outlined.Security)
                }
                !btEnabled -> {
                    Text("El Bluetooth está apagado.", color = colors.text)
                    Spacer(Modifier.height(8.dp))
                    CivicButton("Encender Bluetooth", onClick = {
                        runCatching { enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                    }, icon = Icons.Outlined.Bluetooth)
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CivicButton(
                            if (scanning) "Detener búsqueda" else "Buscar dispositivos",
                            onClick = { if (scanning) viewModel.stopScan() else viewModel.startScan() },
                            icon = Icons.Outlined.BluetoothSearching,
                            enabled = !state.isMovingWithRealData,
                        )
                        CivicButton("Actualizar emparejados", onClick = viewModel::refreshBonded, icon = Icons.Outlined.Refresh, outlined = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Emparejados", style = MaterialTheme.typography.titleMedium, color = colors.secondaryText)
                    if (bonded.isEmpty()) Text("Ninguno", color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium)
                    bonded.forEach { DeviceRow(it, it.address == prefs.obdAdapterAddress, technical) { viewModel.selectAdapter(it) } }
                    val newDevices = discovered.filter { d -> bonded.none { it.address == d.address } }
                    if (newDevices.isNotEmpty() || scanning) {
                        Spacer(Modifier.height(8.dp))
                        Text("Encontrados", style = MaterialTheme.typography.titleMedium, color = colors.secondaryText)
                        newDevices.forEach { DeviceRow(it, it.address == prefs.obdAdapterAddress, technical) { viewModel.selectAdapter(it) } }
                    }
                }
            }
        }

        if (technical) CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Velocidad de lectura")
            Text(
                "Contestó ${honda.answered} de ${honda.asked} consultas y en ${honda.useful} llegó el dato buscado. " +
                    "Promedio: ${honda.averageMs?.let { "$it ms" } ?: "N/D"}.\n" +
                    "Datos comunes: ${honda.standardPerSecond?.let { "%.1f por segundo".format(it) } ?: "midiendo"} (RPM: ${honda.rpmPerSecond?.let { "%.1f".format(it) } ?: "midiendo"}), modo ${honda.readMode.label}.\n" +
                    "Conexión perdida: ${honda.drops}" + (honda.lastDrop?.let { " ($it)" } ?: "") + "\n" +
                    "Datos obsoletos: ${honda.gaps} veces" +
                    if (honda.gaps > 0) ", la más larga ${honda.longestGapMs / 1000} s (${honda.longestGapCause})" else "",
                style = MaterialTheme.typography.bodyMedium, color = colors.text,
            )
            honda.last.toSortedMap().forEach { (command, e) ->
                Text(
                    "$command  ${e.header}  ${e.durationMs} ms  ${if (e.useful) "bien" else if (e.understood) "faltó el dato" else "no sirvió"}\n" + e.raw.joinToString("\n"),
                    color = if (e.useful) colors.secondaryText else if (e.understood) colors.warning else colors.danger,
                    fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        if (technical) CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Registro de comunicación") {
                CivicButton("Limpiar", onClick = viewModel::clearLog, icon = Icons.Outlined.DeleteSweep, outlined = true)
            }
            Spacer(Modifier.height(6.dp))
            if (log.isEmpty()) Text("Sin actividad.", color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.background).padding(8.dp),
            ) {
                log.takeLast(60).reversed().forEach { e ->
                    val color = when (e.direction) {
                        ObdLogEntry.Direction.TX -> colors.primary
                        ObdLogEntry.Direction.RX -> colors.text
                        ObdLogEntry.Direction.INFO -> colors.secondaryText
                        ObdLogEntry.Direction.ERROR -> colors.danger
                    }
                    Text(
                        "${TimeFormat.timeWithSeconds(e.timestampMs)} ${e.direction.symbol} ${e.text}" + (e.durationMs?.let { "  (${it} ms)" } ?: ""),
                        color = color, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: BluetoothDeviceInfo, selected: Boolean, technical: Boolean, onClick: () -> Unit) {
    val colors = CivicTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(Icons.Outlined.Bluetooth, null, tint = if (selected) colors.primary else colors.secondaryText)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(device.name ?: "Dispositivo sin nombre", style = MaterialTheme.typography.titleMedium, color = colors.text)
            if (technical) Text(device.address, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
        }
        if (device.looksLikeObdAdapter) StatusPill("Parece escáner", colors.primary)
        if (selected) {
            Spacer(Modifier.width(6.dp))
            StatusPill("Tu escáner", colors.success)
        }
    }
}

/** Escáner ELM327 WiFi o el emulador del Civic que corre en la PC (tools/emulador-civic). */
@Composable
private fun WifiCard(savedAddress: String?, inUse: Boolean, enabled: Boolean, technical: Boolean, onConnect: (String, String) -> Boolean) {
    val colors = CivicTheme.colors
    val saved = savedAddress?.let { WifiTcpTransport.parse(it) }
    var host by remember { mutableStateOf(saved?.first ?: WifiTcpTransport.DEFAULT_HOST) }
    var port by remember { mutableStateOf((saved?.second ?: WifiTcpTransport.DEFAULT_PORT).toString()) }
    var invalid by remember { mutableStateOf(false) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.text, unfocusedTextColor = colors.text,
        focusedBorderColor = colors.primary, unfocusedBorderColor = colors.outline,
        focusedLabelColor = colors.primary, unfocusedLabelColor = colors.secondaryText,
        cursorColor = colors.primary,
    )
    CivicCard(Modifier.fillMaxWidth()) {
        SectionTitle(if (technical) "Escáner WiFi o emulador en la PC" else "Escáner por WiFi") {
            if (saved != null && inUse) StatusPill("En uso", colors.success)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Conecta el estéreo a la red WiFi del escáner. Casi siempre es ${WifiTcpTransport.DEFAULT_HOST}, puerto ${WifiTcpTransport.DEFAULT_PORT}. " +
                if (!technical) "" else "Para el emulador del Civic escribe la IP que muestra la ventana del emulador en tu PC " +
                "(o ${WifiTcpTransport.ANDROID_EMULATOR_HOST} si usas el emulador de Android Studio). " +
                "Los datos del emulador son simulados.",
            style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it.trim(); invalid = false },
                label = { Text("Dirección IP") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = fieldColors,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = port,
                onValueChange = { v -> port = v.filter { it.isDigit() }.take(5); invalid = false },
                label = { Text("Puerto") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                modifier = Modifier.width(130.dp),
            )
            CivicButton("Conectar", onClick = { invalid = !onConnect(host, port) }, icon = Icons.Outlined.Wifi, enabled = enabled)
        }
        if (invalid) {
            Spacer(Modifier.height(4.dp))
            Text("Revisa la dirección y el puerto (1 a 65535).", color = colors.danger, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
