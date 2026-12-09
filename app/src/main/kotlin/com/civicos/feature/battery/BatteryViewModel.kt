package com.civicos.feature.battery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.database.VoltageSampleEntity
import com.civicos.data.VehicleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class BatteryViewModel @Inject constructor(repository: VehicleRepository) : ViewModel() {
    /** Muestras de las últimas 24 h (una cada ~15 s). */
    val history: StateFlow<List<VoltageSampleEntity>> = repository
        .observeVoltageSince(System.currentTimeMillis() - 24L * 3600 * 1000)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
