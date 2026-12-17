package com.civicos.feature.sport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.datastore.UserPreferencesRepository
import com.civicos.sport.SportModeController
import com.civicos.sport.SportState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SportViewModel @Inject constructor(
    private val controller: SportModeController,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {
    val state: StateFlow<SportState> = controller.state

    init { controller.attachViewer() }

    override fun onCleared() {
        controller.detachViewer()
    }

    fun setSoundEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setSportSoundEnabled(enabled) }
    fun setVolume(volume: Float) = viewModelScope.launch { preferences.setSportVolume(volume.toDouble()) }
    fun setMaxBoost(psi: Double) = viewModelScope.launch {
        preferences.setSportMaxBoostPsi(psi)
        controller.resetPeak()
    }
    fun setCustomSound(whistle: Boolean, uri: String?) = viewModelScope.launch { preferences.setSportSound(whistle, uri) }
    fun testBlowOff() = controller.testBlowOff()
    fun resetPeak() = controller.resetPeak()
}
