package com.civicos.feature.obd

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.datastore.DataSourceMode
import com.civicos.core.datastore.UserPreferencesRepository
import com.civicos.data.VehicleRepository
import com.civicos.vehicle.bluetooth.BluetoothDeviceInfo
import com.civicos.vehicle.bluetooth.BluetoothDeviceScanner
import com.civicos.vehicle.obd.HondaLinkStatus
import com.civicos.vehicle.obd.ObdLogEntry
import com.civicos.vehicle.obd.WifiTcpTransport
import com.civicos.vehicle.usb.UsbObdDevice
import com.civicos.vehicle.usb.UsbObdDevices
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ObdConnectionViewModel @Inject constructor(
    private val repository: VehicleRepository,
    private val preferences: UserPreferencesRepository,
    private val scanner: BluetoothDeviceScanner,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _usbDevices = MutableStateFlow<List<UsbObdDevice>>(emptyList())
    /** Escáneres OBD2 USB conectados ahora mismo. */
    val usbDevices: StateFlow<List<UsbObdDevice>> = _usbDevices.asStateFlow()

    fun refreshUsb() {
        _usbDevices.value = UsbObdDevices.list(context)
    }

    /** Usa el escáner USB: pide el permiso de Android si falta y cambia la fuente a OBD2 real. */
    fun selectUsb(device: UsbObdDevice) {
        stopScan()
        UsbObdDevices.requestPermission(context, device.vendorId, device.productId)
        viewModelScope.launch {
            preferences.setObdAdapter(device.address, device.label)
            preferences.setDataSourceMode(DataSourceMode.OBD_BLUETOOTH)
        }
    }

    /**
     * Usa un escáner WiFi o el emulador del Civic que corre en la PC
     * (tools/emulador-civic). Devuelve false si la dirección no es válida.
     */
    fun selectWifi(host: String, portText: String): Boolean {
        val port = portText.trim().toIntOrNull()
        val cleanHost = host.trim()
        if (cleanHost.isEmpty() || cleanHost.contains(' ') || port == null || port !in 1..65_535) return false
        stopScan()
        viewModelScope.launch {
            preferences.setObdAdapter(WifiTcpTransport.address(cleanHost, port), "WiFi $cleanHost:$port")
            preferences.setDataSourceMode(DataSourceMode.OBD_BLUETOOTH)
        }
        return true
    }

    val log: StateFlow<List<ObdLogEntry>> = repository.obdLog.entries
    val supportedPids: StateFlow<Set<Int>> = repository.supportedPids
    val honda: StateFlow<HondaLinkStatus> = repository.hondaLink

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

    fun useCar() {
        viewModelScope.launch { preferences.setDataSourceMode(DataSourceMode.OBD_BLUETOOTH) }
    }

    fun reconnect() = repository.reconnect()
    fun disconnect() = repository.disconnect()
    fun clearLog() = repository.obdLog.clear()

    override fun onCleared() {
        stopScan()
    }
}
