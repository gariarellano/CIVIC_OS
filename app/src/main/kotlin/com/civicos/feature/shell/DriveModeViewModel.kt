package com.civicos.feature.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.datastore.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Interruptor CONFORT / SPORT de la barra superior. SPORT enciende el sonido del
 * turbo simulado (la misma preferencia que en la pantalla Sport) y pinta la
 * interfaz de rojo; CONFORT lo apaga y la deja en azul.
 */
@HiltViewModel
class DriveModeViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
) : ViewModel() {
    fun setSport(enabled: Boolean) {
        viewModelScope.launch { preferences.setSportSoundEnabled(enabled) }
    }
}
