package com.civicos.feature.maintenance

import androidx.lifecycle.ViewModel
import com.civicos.core.model.MaintenanceItem
import com.civicos.core.model.MaintenanceRecord
import com.civicos.core.model.MaintenanceStatus
import com.civicos.data.MaintenanceRepository
import com.civicos.data.OdometerState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class MaintenanceViewModel @Inject constructor(
    private val repository: MaintenanceRepository,
) : ViewModel() {
    val odometer: StateFlow<OdometerState> = repository.odometer
    val statuses: StateFlow<List<MaintenanceStatus>> = repository.statuses
    val records: StateFlow<List<MaintenanceRecord>> = repository.records
    val startupReminder: StateFlow<List<MaintenanceStatus>> = repository.startupReminder

    fun setOdometer(km: Double) = repository.setOdometer(km)
    fun markDone(item: MaintenanceItem, dateMs: Long, km: Double?, cost: Double?, shop: String?) =
        repository.markDone(item, dateMs, km, cost, shop)
    fun deleteRecord(id: Long) = repository.deleteRecord(id)
    fun setInterval(item: MaintenanceItem, km: Int?, months: Int?) = repository.setInterval(item, km, months)
    fun resetInterval(item: MaintenanceItem) = repository.resetInterval(item)
    fun dismissReminder() = repository.dismissReminder()
}
