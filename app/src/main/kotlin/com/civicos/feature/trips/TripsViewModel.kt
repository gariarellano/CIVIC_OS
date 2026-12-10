package com.civicos.feature.trips

import androidx.lifecycle.ViewModel
import com.civicos.core.database.TripEntity
import com.civicos.data.TripRecorder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class TripsViewModel @Inject constructor(private val recorder: TripRecorder) : ViewModel() {
    val trips: StateFlow<List<TripEntity>> = recorder.trips

    fun finishCurrentTrip() = recorder.finishCurrentTrip()
    fun delete(id: Long) = recorder.deleteTrip(id)
    fun deleteSimulated() = recorder.deleteSimulatedTrips()
}
