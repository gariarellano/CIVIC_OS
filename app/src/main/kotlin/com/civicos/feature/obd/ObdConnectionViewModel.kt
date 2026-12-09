package com.civicos.feature.obd

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.datastore.DataSourceMode
import com.civicos.core.datastore.UserPreferencesRepository
import com.civicos.data.VehicleRepository
import com.civicos.vehicle.bluetooth.BluetoothDeviceInfo
import com.civicos.vehicle.bluetooth.BluetoothDeviceScanner
import com.civicos.vehicle.obd.ObdLogEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ObdConnectionViewModel @Inject constructor(
    private val repository: VehicleRepository,
    private val preferences: UserPreferencesRepository,
    private val scanner: BluetoothDeviceScanner,
) : ViewModel() {

    val log: StateFlow<List<ObdLogEntry>> = repository.obdLog.entries
    val supportedPids: StateFlow<Set<Int>> = repository.supportedPids

    private val _bonded = MutableStateFlow<List<BluetoothDeviceInfo>>(emptyList())
    val bonded: StateFlow<List<BluetoothDeviceInfo>> = _bonded.asStateFlow()

    private val _discovered = MutableStateFlow<List<BluetoothDeviceInfo>>(emptyList())
    val discovered: StateFlow<List<BluetoothDeviceInfo>> = _discovered.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private var scanJob: Job? = null

    val bluetoothSupported: Boolean get() = scanner.isSupported
    val bluetoothEnabled: Boolean get() = scanner.isEnabled

    fun refreshBonded() {
        _bonded.value = scanner.bondedDevices()
    }

    fun startScan() {
        if (_scanning.value) return
        _discovered.value = emptyList()
        _scanning.value = true
        scanJob = viewModelScope.launch {
            try {
                scanner.discover().collect { device ->
                    _discovered.update { list -> if (list.any { it.address == device.address }) list else list + device }
                }
            } catch (_: SecurityException) {
                // Permiso revocado: se detiene la búsqueda.
            } finally {
                _scanning.value = false
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _scanning.value = false
    }

    /** Guarda el adaptador y cambia la fuente de datos a OBD2 real. */
    fun selectAdapter(device: BluetoothDeviceInfo) {
        stopScan()
        viewModelScope.launch {
            preferences.setObdAdapter(device.address, device.name)
            preferences.setDataSourceMode(DataSourceMode.OBD_BLUETOOTH)
        }
    }

    fun useSimulator() {
        viewModelScope.launch { preferences.setDataSourceMode(DataSourceMode.SIMULATOR) }
    }

    fun reconnect() = repository.reconnect()
    fun disconnect() = repository.disconnect()
    fun clearLog() = repository.obdLog.clear()

    override fun onCleared() {
        stopScan()
    }
}
