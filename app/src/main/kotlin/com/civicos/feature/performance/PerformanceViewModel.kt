package com.civicos.feature.performance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.model.AccelerationTimer
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.SpeedUnit
import com.civicos.data.VehicleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccelerationRun(val elapsedMs: Long, val uncertaintyMs: Long, val targetLabel: String, val source: DataSourceType, val atMs: Long)

data class PerformanceUiState(
    val timerState: AccelerationTimer.State = AccelerationTimer.State.WaitingForStop,
    val targetLabel: String = "0 a 100 km/h",
    val history: List<AccelerationRun> = emptyList(),
)

@HiltViewModel
class PerformanceViewModel @Inject constructor(private val repository: VehicleRepository) : ViewModel() {
    private var speedUnit = repository.preferences.value.units.speed
    private var timer = newTimer(speedUnit)

    private val _state = MutableStateFlow(PerformanceUiState(targetLabel = labelFor(speedUnit)))
    val state: StateFlow<PerformanceUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            var lastTimestamp = 0L
            repository.snapshot.collect { s ->
                val unit = repository.preferences.value.units.speed
                if (unit != speedUnit) {
                    speedUnit = unit
                    timer = newTimer(unit)
                    _state.update { it.copy(targetLabel = labelFor(unit), timerState = timer.state) }
                }
                if (s.timestampMs == lastTimestamp || s.timestampMs == 0L) return@collect
                lastTimestamp = s.timestampMs
                val before = timer.state
                val after = timer.update(s.speedKmh, s.timestampMs)
                if (after is AccelerationTimer.State.Finished && before !is AccelerationTimer.State.Finished) {
                    val run = AccelerationRun(after.elapsedMs, after.uncertaintyMs, labelFor(unit), s.source, System.currentTimeMillis())
                    _state.update { it.copy(history = (listOf(run) + it.history).take(10)) }
                }
                _state.update { it.copy(timerState = after) }
            }
        }
    }

    fun reset() {
        timer.reset()
        _state.update { it.copy(timerState = timer.state) }
    }

    private fun newTimer(unit: SpeedUnit) =
        AccelerationTimer(if (unit == SpeedUnit.KMH) 100.0 else AccelerationTimer.SIXTY_MPH_IN_KMH)

    private fun labelFor(unit: SpeedUnit) = if (unit == SpeedUnit.KMH) "0 a 100 km/h" else "0 a 60 mph"
}
