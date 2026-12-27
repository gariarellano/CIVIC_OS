package com.civicos.data

import android.content.Context
import com.civicos.core.common.ApplicationScope
import com.civicos.core.database.AnomalyEventDao
import com.civicos.core.database.AnomalyEventEntity
import com.civicos.core.database.DtcHistoryDao
import com.civicos.core.database.VoltageSampleDao
import com.civicos.core.database.VoltageSampleEntity
import com.civicos.core.datastore.DataSourceMode
import com.civicos.core.datastore.UserPreferences
import com.civicos.core.datastore.UserPreferencesRepository
import com.civicos.core.model.ClearCodesConfirmation
import com.civicos.core.model.ClearCodesResult
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.DtcReadResult
import com.civicos.core.model.FreezeFrameResult
import com.civicos.core.model.VehicleDataSource
import com.civicos.core.model.VehicleSnapshot
import com.civicos.core.model.VehicleWarning
import com.civicos.core.model.WarningEvaluator
import com.civicos.vehicle.bluetooth.BluetoothClassicTransport
import com.civicos.vehicle.obd.HondaLinkStatus
import com.civicos.vehicle.obd.ObdCommunicationLog
import com.civicos.vehicle.obd.ObdPollingConfig
import com.civicos.vehicle.obd.ObdVehicleDataSource
import com.civicos.vehicle.obd.WifiTcpTransport
import com.civicos.vehicle.simulator.SimulatedVehicleDataSource
import com.civicos.vehicle.usb.UsbObdDevices
import com.civicos.vehicle.usb.UsbSerialTransport
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Estadísticas de voltaje de la sesión actual. */
data class BatterySessionStats(
    val minVoltage: Double? = null,
    val maxVoltage: Double? = null,
    /**
     * Voltaje mínimo capturado alrededor del arranque. Con un ELM327 a
     * ~1 consulta por segundo es posible que no se capture el valle real.
     */
    val crankingMinVoltage: Double? = null,
    val crankingCapturedAtMs: Long? = null,
)

/**
 * Punto único de acceso a los datos del vehículo. Selecciona la fuente activa
 * (simulador u OBD2) según las preferencias, registra historial en Room y
 * calcula advertencias. La interfaz nunca habla directamente con el hardware.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class VehicleRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
    private val preferencesRepository: UserPreferencesRepository,
    val simulator: SimulatedVehicleDataSource,
    val obdLog: ObdCommunicationLog,
    private val dtcHistoryDao: DtcHistoryDao,
    private val voltageSampleDao: VoltageSampleDao,
    private val anomalyEventDao: AnomalyEventDao,
) {
    private val switchLock = Mutex()
    private val _activeSource = MutableStateFlow<VehicleDataSource?>(null)
    val activeSource: StateFlow<VehicleDataSource?> = _activeSource.asStateFlow()

    private val _lastDtcResult = MutableStateFlow<DtcReadResult?>(null)
    val lastDtcResult: StateFlow<DtcReadResult?> = _lastDtcResult.asStateFlow()

    private val _batteryStats = MutableStateFlow(BatterySessionStats())
    val batteryStats: StateFlow<BatterySessionStats> = _batteryStats.asStateFlow()

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(scope, SharingStarted.Eagerly, UserPreferences.DEFAULT)

    val snapshot: StateFlow<VehicleSnapshot> = _activeSource
        .flatMapLatest { it?.snapshot ?: flowOf(VehicleSnapshot.EMPTY) }
        .stateIn(scope, SharingStarted.Eagerly, VehicleSnapshot.EMPTY)

    val connectionState: StateFlow<ConnectionState> = _activeSource
        .flatMapLatest { it?.connectionState ?: flowOf(ConnectionState.Disconnected) }
        .stateIn(scope, SharingStarted.Eagerly, ConnectionState.Disconnected)

    /** PIDs soportados (sólo aplica al adaptador real). */
    val supportedPids: StateFlow<Set<Int>> = _activeSource
        .flatMapLatest { (it as? ObdVehicleDataSource)?.supportedPids ?: flowOf(emptySet()) }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** Cómo contestan los datos Honda (sólo aplica al adaptador real). */
    val hondaLink: StateFlow<HondaLinkStatus> = _activeSource
        .flatMapLatest { (it as? ObdVehicleDataSource)?.hondaLink ?: flowOf(HondaLinkStatus()) }
        .stateIn(scope, SharingStarted.Eagerly, HondaLinkStatus())

    /** Fuente OBD2 real activa, o null con el simulador. */
    val obdSource: StateFlow<ObdVehicleDataSource?> = _activeSource
        .map { it as? ObdVehicleDataSource }
        .stateIn(scope, SharingStarted.Eagerly, null)

    // El Civic 2013 usa TPMS indirecto (sin sensores de presión): no se muestran llantas.
    val warnings: StateFlow<Set<VehicleWarning>> = combine(snapshot, _lastDtcResult) { s, dtc ->
        WarningEvaluator.evaluate(s, hasStoredDtcs = dtc != null && dtc.engineCodes.isNotEmpty() && dtc.source == s.source)
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    init {
        // Cambia de fuente cuando cambian las preferencias relevantes.
        scope.launch {
            preferencesRepository.preferences
                .map { SourceConfig(it.dataSourceMode, it.obdAdapterAddress, it.obdAdapterName, it.obdFastPollMs, it.obdAutoReconnect) }
                .distinctUntilChanged()
                .collect { applySourceConfig(it) }
        }
        scope.launch { recordVoltageHistory() }
        scope.launch { recordAnomalies() }
        scope.launch { trackBatteryStats() }
        scope.launch {
            val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
            voltageSampleDao.deleteOlderThan(weekAgo)
            anomalyEventDao.deleteOlderThan(System.currentTimeMillis() - 30L * 24 * 3600 * 1000)
        }
    }

    private data class SourceConfig(
        val mode: DataSourceMode,
        val address: String?,
        val name: String?,
        val fastPollMs: Long,
        val autoReconnect: Boolean,
    )

    private suspend fun applySourceConfig(config: SourceConfig) = switchLock.withLock {
        _activeSource.value?.stop()
        _lastDtcResult.value = null
        _batteryStats.value = BatterySessionStats()
        val next: VehicleDataSource? = when (config.mode) {
            DataSourceMode.SIMULATOR -> simulator
            DataSourceMode.OBD_BLUETOOTH -> config.address?.let { address ->
                ObdVehicleDataSource(
                    transportFactory = {
                        // "usb:VVVV:PPPP" = escáner USB; "tcp:host:puerto" = WiFi o emulador;
                        // cualquier otra cosa es una dirección Bluetooth.
                        val usb = UsbObdDevices.parse(address)
                        val tcp = WifiTcpTransport.parse(address)
                        when {
                            usb != null -> UsbSerialTransport(context, usb.first, usb.second, config.name)
                            tcp != null -> WifiTcpTransport(tcp.first, tcp.second, config.name)
                            else -> BluetoothClassicTransport(context, address, config.name)
                        }
                    },
                    scope = scope,
                    config = ObdPollingConfig(fastIntervalMs = config.fastPollMs, autoReconnect = config.autoReconnect),
                    log = obdLog,
                )
            }
        }
        _activeSource.value = next
        next?.start()
    }

    /** Reintenta la conexión con el adaptador seleccionado. */
    fun reconnect() {
        scope.launch {
            switchLock.withLock {
                val source = _activeSource.value ?: return@withLock
                source.stop()
                source.start()
            }
        }
    }

    /** Detiene la fuente activa (p. ej. desconexión manual del OBD2). */
    fun disconnect() {
        scope.launch { switchLock.withLock { _activeSource.value?.stop() } }
    }

    suspend fun readTroubleCodes(): DtcReadResult {
        val source = _activeSource.value
            ?: return DtcReadResult(emptyList(), errorMessage = "No hay fuente de datos activa", source = DataSourceType.NONE, timestampMs = System.currentTimeMillis())
        val result = source.readTroubleCodes()
        _lastDtcResult.value = result
        result.codes.forEach {
            dtcHistoryDao.recordSeen(it.displayCode, it.kind.name, simulated = result.source.isSimulated, nowMs = result.timestampMs)
        }
        return result
    }

    suspend fun readFreezeFrame(): FreezeFrameResult =
        _activeSource.value?.readFreezeFrame() ?: FreezeFrameResult(null, "No hay fuente de datos activa")

    /**
     * Borra los códigos con la confirmación del usuario, deja constancia en el
     * registro de anomalías y vuelve a leer los códigos para mostrar el resultado.
     */
    suspend fun clearTroubleCodes(confirmation: ClearCodesConfirmation): ClearCodesResult {
        val source = _activeSource.value
            ?: return ClearCodesResult(false, "No hay fuente de datos activa", DataSourceType.NONE, System.currentTimeMillis())
        val result = source.clearTroubleCodes(confirmation)
        anomalyEventDao.insert(
            AnomalyEventEntity(
                timestampMs = result.timestampMs,
                type = if (result.success) "DTC_CLEARED" else "DTC_CLEAR_FAILED",
                message = if (result.success) "Códigos borrados por el usuario" else "Intento de borrar códigos: ${result.message}",
                simulated = result.source.isSimulated,
            ),
        )
        if (result.success) readTroubleCodes()
        return result
    }

    fun observeDtcHistory() = dtcHistoryDao.observeAll()
    fun observeAnomalies() = anomalyEventDao.observeRecent()
    fun observeVoltageSince(sinceMs: Long) = voltageSampleDao.observeSince(sinceMs)

    suspend fun clearSimulatedDtcHistory() = dtcHistoryDao.deleteSimulated()

    private suspend fun recordVoltageHistory() {
        var lastSavedMs = 0L
        snapshot.collect { s ->
            val v = s.batteryVoltage ?: return@collect
            if (s.timestampMs - lastSavedMs >= VOLTAGE_SAMPLE_INTERVAL_MS) {
                lastSavedMs = s.timestampMs
                voltageSampleDao.insert(
                    VoltageSampleEntity(timestampMs = s.timestampMs, voltage = v, engineRunning = s.engineRunning, simulated = s.source.isSimulated),
                )
            }
        }
    }

    private suspend fun recordAnomalies() {
        var previous: Set<VehicleWarning> = emptySet()
        warnings.collect { current ->
            val source = snapshot.value.source
            (current - previous).forEach { w ->
                anomalyEventDao.insert(
                    AnomalyEventEntity(
                        timestampMs = System.currentTimeMillis(),
                        type = w.name,
                        message = w.label,
                        simulated = source.isSimulated,
                    ),
                )
            }
            previous = current
        }
    }

    private suspend fun trackBatteryStats() {
        var wasRunning: Boolean? = null
        val recent = ArrayDeque<Pair<Long, Double>>()
        snapshot.collect { s ->
            val v = s.batteryVoltage ?: return@collect
            recent.addLast(s.timestampMs to v)
            while (recent.isNotEmpty() && s.timestampMs - recent.first().first > CRANK_WINDOW_MS) recent.removeFirst()
            val stats = _batteryStats.value
            var updated = stats.copy(
                minVoltage = minOf(stats.minVoltage ?: v, v),
                maxVoltage = maxOf(stats.maxVoltage ?: v, v),
            )
            if (wasRunning == false && s.engineRunning == true) {
                updated = updated.copy(
                    crankingMinVoltage = recent.minOf { it.second },
                    crankingCapturedAtMs = s.timestampMs,
                )
            }
            wasRunning = s.engineRunning
            _batteryStats.value = updated
        }
    }

    companion object {
        private const val VOLTAGE_SAMPLE_INTERVAL_MS = 15_000L
        private const val CRANK_WINDOW_MS = 4_000L
    }
}
