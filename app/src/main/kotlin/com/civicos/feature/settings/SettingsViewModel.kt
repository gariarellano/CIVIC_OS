package com.civicos.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.datastore.DataSourceMode
import com.civicos.core.datastore.ThemeMode
import com.civicos.core.datastore.UserPreferences
import com.civicos.core.datastore.UserPreferencesRepository
import com.civicos.core.model.DistanceUnit
import com.civicos.core.model.PressureUnit
import com.civicos.core.model.SpeedUnit
import com.civicos.core.model.TemperatureUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: UserPreferencesRepository,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.DEFAULT)

    private fun save(block: suspend UserPreferencesRepository.() -> Unit) {
        viewModelScope.launch { repository.block() }
    }

    fun setSpeedUnit(u: SpeedUnit) = save { this.setSpeedUnit(u) }
    fun setTemperatureUnit(u: TemperatureUnit) = save { this.setTemperatureUnit(u) }
    fun setPressureUnit(u: PressureUnit) = save { this.setPressureUnit(u) }
    fun setDistanceUnit(u: DistanceUnit) = save { this.setDistanceUnit(u) }
    fun setThemeMode(m: ThemeMode) = save { this.setThemeMode(m) }
    fun setDataSourceMode(m: DataSourceMode) = save { this.setDataSourceMode(m) }
    fun setFastPoll(ms: Long) = save { this.setObdFastPollMs(ms) }
    fun setAutoReconnect(enabled: Boolean) = save { this.setObdAutoReconnect(enabled) }
    fun setLowVoltageAlert(v: Double) = save { this.setLowVoltageAlert(v) }
    fun setAnimationsEnabled(enabled: Boolean) = save { this.setAnimationsEnabled(enabled) }
    fun setTankLiters(liters: Double) = save { this.setTankLiters(liters) }
    /** Al salir del modo técnico también se deja el simulador: la vista normal sólo enseña el auto. */
    fun setTechnicalMode(enabled: Boolean) = save {
        this.setTechnicalMode(enabled)
        if (!enabled) this.setDataSourceMode(DataSourceMode.OBD_BLUETOOTH)
    }
    fun setAutostart(enabled: Boolean) = save { this.setAutostartOnBoot(enabled) }
}
