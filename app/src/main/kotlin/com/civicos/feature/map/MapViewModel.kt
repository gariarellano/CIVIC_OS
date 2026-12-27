package com.civicos.feature.map

import android.location.Location
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.model.MapFollow
import com.civicos.core.model.StreetCell
import com.civicos.core.model.StreetMatcher
import com.civicos.data.StreetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface StreetState {
    /** Todavía no hay posición, o la última ya es vieja. */
    data object NoFix : StreetState
    data object Loading : StreetState
    /** Hay posición, pero no se han podido bajar las calles de esta zona. */
    data object NoStreets : StreetState
    data object NotOnStreet : StreetState
    data object Unnamed : StreetState
    data class OnStreet(val name: String) : StreetState
}

@HiltViewModel
class MapViewModel @Inject constructor(private val streets: StreetRepository) : ViewModel() {
    private val matcher = StreetMatcher()
    private val _street = MutableStateFlow<StreetState>(StreetState.NoFix)
    val street: StateFlow<StreetState> = _street.asStateFlow()
    private var job: Job? = null
    private var shownCell: StreetCell? = null

    /** Se llama cada segundo con la última posición conocida. */
    fun onLocation(fix: Location?) {
        val ageMs = fix?.let { (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos) / 1_000_000 }
        if (fix == null || ageMs == null || ageMs > MAX_FIX_AGE_MS) {
            job?.cancel()
            _street.value = StreetState.NoFix
            return
        }
        // Una descarga en curso termina antes de atender la siguiente posición.
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val cell = StreetCell.of(fix.latitude, fix.longitude)
            // En otra zona el letrero anterior ya no vale mientras se bajan las calles.
            if (cell != shownCell && _street.value !is StreetState.NoStreets) _street.value = StreetState.Loading
            val ways = streets.streets(cell)
            shownCell = cell
            _street.value = if (ways == null) StreetState.NoStreets else {
                val moving = fix.hasSpeed() && fix.speed >= MapFollow.MIN_SPEED_FOR_BEARING
                val way = matcher.match(
                    ways, fix.latitude, fix.longitude,
                    bearingDeg = if (moving && fix.hasBearing()) fix.bearing.toDouble() else null,
                    accuracyM = if (fix.hasAccuracy()) fix.accuracy.toDouble() else null,
                )
                when {
                    way == null -> StreetState.NotOnStreet
                    way.name == null -> StreetState.Unnamed
                    else -> StreetState.OnStreet(way.name!!)
                }
            }
        }
    }

    private companion object {
        const val MAX_FIX_AGE_MS = 10_000L
    }
}
