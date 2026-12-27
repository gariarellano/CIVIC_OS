package com.civicos.feature.settings

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.civicos.BuildConfig
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.SettingRow
import com.civicos.data.BackupManager
import com.civicos.update.UpdateManager
import com.civicos.update.UpdateState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Vive mientras la app está abierta: también lo usa el aviso de Inicio. */
@HiltViewModel
class UpdateViewModel @Inject constructor(private val updates: UpdateManager) : ViewModel() {
    val state: StateFlow<UpdateState> = updates.state

    suspend fun watch() = updates.watch()
    fun check() { viewModelScope.launch { updates.check() } }
    fun download() { viewModelScope.launch { updates.download() } }
    fun install() { viewModelScope.launch { updates.install() } }
    fun canInstall() = updates.canInstall()
    fun permissionIntent() = updates.permissionIntent()
}

@HiltViewModel
class BackupViewModel @Inject constructor(private val backup: BackupManager) : ViewModel() {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _readyToRestore = MutableStateFlow(false)
    val readyToRestore: StateFlow<Boolean> = _readyToRestore.asStateFlow()

    fun say(text: String) { _message.value = text }

    fun save(target: Uri) {
        viewModelScope.launch {
            _message.value = "Guardando el respaldo…"
            _message.value = runCatching { backup.save(target) }
                .fold({ "Respaldo guardado. Cópialo a una USB o a tu nube." }, { "No se pudo guardar el respaldo en ese lugar." })
        }
    }

    fun open(source: Uri) {
        viewModelScope.launch {
            _message.value = "Revisando el respaldo…"
            val problem = backup.prepareRestore(source)
            _message.value = problem
            _readyToRestore.value = problem == null
        }
    }

    fun confirm() = backup.confirmRestore()

    fun cancel() {
        backup.cancelRestore()
        _readyToRestore.value = false
    }
}

/** Versión instalada y actualizaciones. [moving]: con el auto en marcha no se instala nada. */
@Composable
fun UpdateCard(moving: Boolean, viewModel: UpdateViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val colors = CivicTheme.colors
    val s by viewModel.state.collectAsStateWithLifecycle()
    val release = s.release
    val progress = s.progress
    CivicCard(Modifier.fillMaxWidth()) {
        SectionTitle("Actualizaciones")
        val title = when {
            release == null -> "Tienes Civic OS ${BuildConfig.VERSION_NAME}"
            s.ready -> "Civic OS ${release.version} está lista para instalar"
            else -> "Hay una versión nueva: Civic OS ${release.version}"
        }
        val detail = s.message ?: when {
            progress != null -> "Descargando ${(progress * 100).roundToInt()} %"
            release == null -> "Se busca sola al abrir la app, cuando hay internet."
            s.ready && moving -> "Detén el auto para instalarla."
            s.ready -> "Android te pedirá confirmar. Tus viajes y ajustes se quedan."
            else -> "Pesa ${release.bytes / 1_000_000} MB. Tienes la ${BuildConfig.VERSION_NAME}."
        }
        SettingRow(title, subtitle = detail) {
            when {
                progress != null -> Unit
                release == null -> CivicButton(
                    if (s.checking) "Buscando…" else "Buscar", onClick = viewModel::check, icon = Icons.Outlined.SystemUpdate,
                    outlined = true, enabled = !s.checking,
                )
                !s.ready -> CivicButton("Descargar", onClick = viewModel::download, icon = Icons.Outlined.SystemUpdate)
                else -> CivicButton(
                    "Instalar", enabled = !moving, icon = Icons.Outlined.SystemUpdate,
                    onClick = {
                        // La primera vez Android manda a su pantalla de permiso; al volver se toca otra vez.
                        if (viewModel.canInstall()) viewModel.install() else runCatching { context.startActivity(viewModel.permissionIntent()) }
                    },
                )
            }
        }
        if (progress != null) {
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), color = colors.primary, trackColor = colors.cardElevated)
        }
    }
}

/** Respaldar y restaurar los datos del usuario en un archivo. */
@Composable
fun BackupCard(viewModel: BackupViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val message by viewModel.message.collectAsStateWithLifecycle()
    val ready by viewModel.readyToRestore.collectAsStateWithLifecycle()
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(viewModel::save) }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::open) }
    fun orExplain(action: () -> Unit) = try {
        action()
    } catch (e: ActivityNotFoundException) {
        viewModel.say("Este estéreo no tiene explorador de archivos de Android, así que no se puede elegir dónde guardar.")
    }
    if (ready) RestoreDialog(onConfirm = viewModel::confirm, onDismiss = viewModel::cancel)
    CivicCard(Modifier.fillMaxWidth()) {
        SectionTitle("Tus datos")
        SettingRow("Respaldar", subtitle = message ?: "Guarda viajes, mantenimiento, kilometraje y ajustes en un archivo.") {
            CivicButton("Guardar", icon = Icons.Outlined.Save, onClick = {
                orExplain { saver.launch("civic-os-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.zip") }
            })
        }
        SettingRow("Restaurar", subtitle = "Cambia todo lo que hay ahora por lo que tenga el respaldo.") {
            CivicButton("Elegir archivo", icon = Icons.Outlined.Restore, outlined = true, onClick = { orExplain { opener.launch(arrayOf("*/*")) } })
        }
    }
}

@Composable
private fun RestoreDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = CivicTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardElevated,
        title = { Text("¿Restaurar este respaldo?", color = colors.text) },
        text = {
            Text(
                "Se borran los viajes, el mantenimiento, el kilometraje y los ajustes que tienes ahora, y quedan los del respaldo. " +
                    "Civic OS se cierra y se abre solo.",
                color = colors.text, fontSize = 18.sp,
            )
        },
        confirmButton = { CivicButton("Restaurar", onClick = onConfirm, color = colors.danger) },
        dismissButton = { CivicButton("Cancelar", onClick = onDismiss, outlined = true, color = colors.secondaryText) },
    )
}
