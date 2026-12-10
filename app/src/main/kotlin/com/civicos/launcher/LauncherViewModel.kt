package com.civicos.launcher

import android.content.Intent
import android.provider.MediaStore
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.datastore.UserPreferencesRepository
import com.civicos.media.NowPlaying
import com.civicos.media.NowPlayingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Solicitud abierta del selector de app para un acceso del dock. */
data class PickerRequest(
    val shortcut: DockShortcut,
    val suggested: List<InstalledApp>,
    val message: String,
)

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val launcher: AppLauncherRepository,
    private val preferences: UserPreferencesRepository,
    private val nowPlayingRepository: NowPlayingRepository,
) : ViewModel() {

    val apps: StateFlow<List<InstalledApp>> = launcher.apps

    val dockChoices: StateFlow<Map<String, String>> = preferences.dockChoices
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val nowPlaying: StateFlow<NowPlaying?> = nowPlayingRepository.nowPlaying
    val hasMediaPermission: StateFlow<Boolean> = nowPlayingRepository.hasPermission

    private val _picker = MutableStateFlow<PickerRequest?>(null)
    val picker: StateFlow<PickerRequest?> = _picker.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    init {
        refreshApps()
    }

    fun refreshApps() {
        viewModelScope.launch { launcher.refresh() }
    }

    /** Ícono a mostrar en el dock: la app elegida o la mejor candidata instalada. */
    fun iconFor(shortcut: DockShortcut, apps: List<InstalledApp>, choices: Map<String, String>): InstalledApp? {
        if (shortcut.internal) return null
        launcher.findByKey(choices[shortcut.name])?.let { return it }
        val candidates = ShortcutResolver.candidates(shortcut, apps)
        val known = candidates.firstOrNull { it.packageName in shortcut.knownPackages }
        return known ?: candidates.singleOrNull()
    }

    /** Abre la app asociada al acceso. Devuelve false si debe manejarse dentro de Civic OS. */
    fun openShortcut(shortcut: DockShortcut): Boolean {
        if (shortcut.internal) return false
        viewModelScope.launch {
            val apps = launcher.apps.value.ifEmpty { launcher.refresh() }
            val saved = preferences.dockChoices.first()[shortcut.name]
            if (saved != null && launcher.launchKey(saved)) return@launch

            val candidates = ShortcutResolver.candidates(shortcut, apps)
            val known = candidates.firstOrNull { it.packageName in shortcut.knownPackages }
            when {
                known != null && shortcut !in PROJECTION -> launcher.launch(known)
                candidates.size == 1 -> {
                    if (launcher.launch(candidates.first())) preferences.setDockChoice(shortcut.name, candidates.first().key)
                }
                shortcut == DockShortcut.CAMERA && candidates.isEmpty() &&
                    launcher.start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) -> Unit
                else -> _picker.value = PickerRequest(
                    shortcut = shortcut,
                    suggested = candidates,
                    message = when {
                        candidates.isEmpty() -> "No encontré una app para ${shortcut.label}. Elige cuál abrir:"
                        else -> "Elige la app que se abrirá con ${shortcut.label}. Se recordará tu elección (mantén presionado para cambiarla)."
                    },
                )
            }
        }
        return true
    }

    /** Mantener presionado: volver a elegir la app del acceso. */
    fun repickShortcut(shortcut: DockShortcut) {
        if (shortcut.internal) return
        _picker.value = PickerRequest(
            shortcut = shortcut,
            suggested = ShortcutResolver.candidates(shortcut, launcher.apps.value),
            message = "Elige la app que se abrirá con ${shortcut.label}:",
        )
    }

    fun choose(shortcut: DockShortcut, app: InstalledApp) {
        _picker.value = null
        viewModelScope.launch {
            preferences.setDockChoice(shortcut.name, app.key)
            if (!launcher.launch(app)) _toast.value = "No se pudo abrir ${app.label}"
        }
    }

    fun dismissPicker() {
        _picker.value = null
    }

    fun launch(app: InstalledApp) {
        if (!launcher.launch(app)) _toast.value = "No se pudo abrir ${app.label}"
    }

    fun consumeToast() {
        _toast.value = null
    }

    fun resetDockChoices() {
        viewModelScope.launch { preferences.clearDockChoices() }
    }

    fun openHomeSettings() {
        if (!launcher.start(Intent(Settings.ACTION_HOME_SETTINGS))) {
            launcher.start(Intent(Settings.ACTION_SETTINGS))
        }
    }

    fun openMediaPermission() {
        launcher.start(nowPlayingRepository.openSettingsIntent())
    }

    fun openMediaSource() {
        nowPlayingRepository.sourceLaunchIntent()?.let { launcher.start(it) }
    }

    fun playPause() = nowPlayingRepository.playPause()
    fun next() = nowPlayingRepository.next()
    fun previous() = nowPlayingRepository.previous()

    companion object {
        private val PROJECTION = setOf(DockShortcut.ANDROID_AUTO, DockShortcut.CARPLAY)
    }
}
