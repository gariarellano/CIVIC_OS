package com.civicos.feature.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.database.AnomalyEventEntity
import com.civicos.core.database.DtcHistoryEntity
import com.civicos.core.model.ClearCodesConfirmation
import com.civicos.core.model.ClearCodesResult
import com.civicos.core.model.DtcReadResult
import com.civicos.core.model.FreezeFrameResult
import com.civicos.data.VehicleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val repository: VehicleRepository,
) : ViewModel() {

    val lastResult: StateFlow<DtcReadResult?> = repository.lastDtcResult

    val history: StateFlow<List<DtcHistoryEntity>> = repository.observeDtcHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val anomalies: StateFlow<List<AnomalyEventEntity>> = repository.observeAnomalies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _reading = MutableStateFlow(false)
    val reading: StateFlow<Boolean> = _reading.asStateFlow()

    /** Historial en memoria (últimos ~2 min) para la gráfica de temperatura. */
    private val _coolantHistory = MutableStateFlow<List<Float>>(emptyList())
    val coolantHistory: StateFlow<List<Float>> = _coolantHistory.asStateFlow()

    init {
        viewModelScope.launch {
            var lastMs = 0L
            repository.snapshot.collect { s ->
                val t = s.coolantTempC ?: return@collect
                if (s.timestampMs - lastMs >= 1_000) {
                    lastMs = s.timestampMs
                    _coolantHistory.value = (_coolantHistory.value + t.toFloat()).takeLast(120)
                }
            }
        }
    }

    fun readCodes() {
        if (_reading.value) return
        viewModelScope.launch {
            _reading.value = true
            try {
                repository.readTroubleCodes()
            } finally {
                _reading.value = false
            }
        }
    }

    private val _freezeFrame = MutableStateFlow<FreezeFrameResult?>(null)
    val freezeFrame: StateFlow<FreezeFrameResult?> = _freezeFrame.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _clearResult = MutableStateFlow<ClearCodesResult?>(null)
    val clearResult: StateFlow<ClearCodesResult?> = _clearResult.asStateFlow()

    fun readFreezeFrame() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                _freezeFrame.value = repository.readFreezeFrame()
            } finally {
                _busy.value = false
            }
        }
    }

    /** Sólo se llama desde el diálogo de confirmación. */
    fun clearCodesConfirmed() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                _clearResult.value = repository.clearTroubleCodes(ClearCodesConfirmation(System.currentTimeMillis()))
                if (_clearResult.value?.success == true) _freezeFrame.value = null
            } finally {
                _busy.value = false
            }
        }
    }

    fun clearSimulatedHistory() {
        viewModelScope.launch { repository.clearSimulatedDtcHistory() }
    }
}
