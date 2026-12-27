package com.civicos.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.civicos.core.common.ApplicationScope
import com.civicos.core.database.MaintenanceDao
import com.civicos.core.database.MaintenanceIntervalEntity
import com.civicos.core.database.MaintenanceRecordEntity
import com.civicos.core.database.TripDao
import com.civicos.core.model.CounterOdometer
import com.civicos.core.model.MaintenanceEvaluator
import com.civicos.core.model.MaintenanceInterval
import com.civicos.core.model.MaintenanceItem
import com.civicos.core.model.MaintenanceRecord
import com.civicos.core.model.MaintenanceStatus
import com.civicos.core.model.OdometerCalculator
import com.civicos.core.model.SevereUseDetector
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Kilometraje calculado. [km] es null hasta que el usuario captura el del tablero. */
data class OdometerState(
    val km: Double? = null,
    /** Momento en que se capturó o corrigió el kilometraje. */
    val baseSetAtMs: Long? = null,
    /** El contador del auto se reinició: hay que volver a capturar el tablero. */
    val needsConfirmation: Boolean = false,
)

/**
 * Control de mantenimiento: kilometraje (capturado + avance del contador del auto, o los km
 * de los viajes mientras el auto no haya dado ese contador),
 * intervalos editables, servicios hechos y aviso al arrancar.
 *
 * Los viajes del simulador nunca suman km al kilometraje real.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class MaintenanceRepository @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val dataStore: DataStore<Preferences>,
    private val dao: MaintenanceDao,
    private val tripDao: TripDao,
    private val trips: TripRecorder,
    private val vehicle: VehicleRepository,
) {
    private object Keys {
        val baseKm = doublePreferencesKey("odometer_base_km")
        val baseAtMs = longPreferencesKey("odometer_base_at_ms")
        val offsetKm = doublePreferencesKey("odometer_offset_km")
        val hotSeconds = longPreferencesKey("oil_hot_seconds")
        val anchorKm = doublePreferencesKey("odometer_anchor_km")
        val anchorCounter = intPreferencesKey("odometer_anchor_counter")
        val lastCounter = intPreferencesKey("odometer_last_counter")
        val confirm = booleanPreferencesKey("odometer_needs_confirmation")
    }

    private fun Preferences.counterOdometer(): CounterOdometer? {
        val km = this[Keys.anchorKm] ?: return null
        val anchor = this[Keys.anchorCounter] ?: return null
        return CounterOdometer(km, anchor, this[Keys.lastCounter] ?: anchor, this[Keys.confirm] ?: false)
    }

    private fun MutablePreferences.setCounter(value: CounterOdometer?) {
        if (value == null) {
            listOf(Keys.anchorKm, Keys.anchorCounter, Keys.lastCounter, Keys.confirm).forEach { remove(it) }
        } else {
            this[Keys.anchorKm] = value.anchorKm
            this[Keys.anchorCounter] = value.anchorCounter
            this[Keys.lastCounter] = value.lastCounter
            this[Keys.confirm] = value.needsConfirmation
        }
    }

    private data class OdometerBase(val km: Double?, val atMs: Long, val offsetKm: Double, val counter: CounterOdometer?)

    private val prefs: Flow<Preferences> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }

    private val base: Flow<OdometerBase> = prefs.map {
        OdometerBase(it[Keys.baseKm], it[Keys.baseAtMs] ?: 0L, it[Keys.offsetKm] ?: 0.0, it.counterOdometer())
    }.distinctUntilChanged()

    /** Km del viaje real en curso (0 si no hay o si es simulado). */
    private val currentRealTripKm: Flow<Double> = trips.currentTrip
        .map { t -> if (t != null && t.source.isReal) t.distanceKm else 0.0 }
        .distinctUntilChanged()

    val odometer: StateFlow<OdometerState> = base.flatMapLatest { b ->
        combine(tripDao.observeRealKmSince(b.atMs), currentRealTripKm) { saved, current ->
            val byTrips = OdometerCalculator.current(b.km, saved, current, b.offsetKm)
            OdometerState(
                km = if (byTrips == null) null else b.counter?.km ?: byTrips,
                baseSetAtMs = b.km?.let { b.atMs },
                needsConfirmation = b.counter?.needsConfirmation == true,
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, OdometerState())

    val records: StateFlow<List<MaintenanceRecord>> = dao.observeRecords()
        .map { list -> list.mapNotNull { it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val intervals: StateFlow<Map<MaintenanceItem, MaintenanceInterval>> = dao.observeIntervals()
        .map { list ->
            val custom = list.mapNotNull { e ->
                MaintenanceItem.entries.firstOrNull { it.name == e.item }?.let { it to MaintenanceInterval(e.km, e.months) }
            }.toMap()
            MaintenanceItem.entries.associateWith { custom[it] ?: it.defaultInterval }
        }
        .stateIn(scope, SharingStarted.Eagerly, MaintenanceItem.entries.associateWith { it.defaultInterval })

    private val hotSeconds: Flow<Long> = prefs.map { it[Keys.hotSeconds] ?: 0L }.distinctUntilChanged()

    /** Motivo de uso pesado desde el último cambio de aceite (o null). */
    val severeReason: StateFlow<String?> = records
        .map { list -> list.firstOrNull { it.item == MaintenanceItem.OIL }?.dateMs }
        .distinctUntilChanged()
        .flatMapLatest { lastOil ->
            if (lastOil == null) {
                flow { emit(null) }
            } else {
                combine(tripDao.observeRealDistancesSince(lastOil), hotSeconds) { distances, hot ->
                    SevereUseDetector.reason(distances, hot / 60.0)
                }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val minuteTicker: Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000)
        }
    }

    val statuses: StateFlow<List<MaintenanceStatus>> = combine(
        odometer, records, intervals, severeReason, minuteTicker,
    ) { odo, recs, ints, severe, now ->
        MaintenanceItem.entries.map { item ->
            MaintenanceEvaluator.evaluate(
                item = item,
                interval = ints[item] ?: item.defaultInterval,
                last = recs.firstOrNull { it.item == item },
                odometerKm = odo.km,
                nowMs = now,
                severeReason = severe,
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val nextService: StateFlow<MaintenanceStatus?> = statuses
        .map { MaintenanceEvaluator.nextService(it) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val _startupReminder = MutableStateFlow<List<MaintenanceStatus>>(emptyList())
    /** Servicios que ya tocan; se muestran una vez al arrancar el motor. */
    val startupReminder: StateFlow<List<MaintenanceStatus>> = _startupReminder.asStateFlow()

    init {
        watchEngineStart()
        trackHotEngine()
        trackDistanceCounter()
    }

    /** Sigue el contador de km del auto, incluso lo que avanzó con Civic OS apagado. */
    private fun trackDistanceCounter() {
        scope.launch {
            combine(vehicle.snapshot, base.map { it.km != null && it.counter == null }.distinctUntilChanged()) { s, unanchored ->
                s.distanceSinceClearKm?.takeIf { s.source.isReal } to unanchored
            }.distinctUntilChanged().collect { (counter, _) ->
                if (counter == null || vehicle.snapshot.value.isStale(System.currentTimeMillis())) return@collect
                // Los km por viajes sólo se usan para empezar si se capturó sin conexión.
                val b = base.first()
                val saved = tripDao.observeRealKmSince(b.atMs).first()
                val byTrips = OdometerCalculator.current(b.km, saved, currentRealTripKm.first(), b.offsetKm)
                dataStore.edit { p ->
                    if (p[Keys.baseKm] == null || p[Keys.baseAtMs] != b.atMs) return@edit
                    val previous = p.counterOdometer()
                    p.setCounter(
                        when {
                            previous != null -> previous.onReading(counter)
                            byTrips != null && counter < CounterOdometer.SATURATED -> CounterOdometer(byTrips, counter)
                            else -> null
                        },
                    )
                }
            }
        }
    }

    /**
     * Detecta el arranque: motor encendido después de estar apagado, o después
     * de un minuto sin datos (el estéreo despertó con el auto ya encendido).
     */
    private fun watchEngineStart() {
        scope.launch {
            var lastRunningMs = 0L
            vehicle.snapshot.collect { s ->
                if (s.engineRunning != true || s.timestampMs == 0L) {
                    if (s.engineRunning == false) lastRunningMs = 0L
                    return@collect
                }
                val isStart = lastRunningMs == 0L || s.timestampMs - lastRunningMs > START_GAP_MS
                lastRunningMs = s.timestampMs
                if (isStart) {
                    // Espera a que el kilometraje y los registros estén cargados.
                    delay(1_500)
                    val due = MaintenanceEvaluator.reminders(statuses.value)
                    if (due.isNotEmpty()) _startupReminder.value = due
                }
            }
        }
    }

    /** Acumula minutos con el refrigerante muy caliente (sólo datos reales). */
    private fun trackHotEngine() {
        scope.launch {
            var lastMs = 0L
            var pendingMs = 0L
            vehicle.snapshot.collect { s ->
                val hot = s.source.isReal && s.engineRunning == true &&
                    (s.coolantTempC ?: 0.0) >= SevereUseDetector.HOT_COOLANT_C
                if (hot && lastMs != 0L) {
                    val dt = s.timestampMs - lastMs
                    if (dt in 1..5_000) pendingMs += dt
                }
                lastMs = if (hot) s.timestampMs else 0L
                if (pendingMs >= 60_000) {
                    val add = pendingMs / 1000
                    pendingMs = 0
                    dataStore.edit { it[Keys.hotSeconds] = (it[Keys.hotSeconds] ?: 0L) + add }
                }
            }
        }
    }

    fun dismissReminder() {
        _startupReminder.value = emptyList()
    }

    /** Captura o corrige el kilometraje del tablero. */
    fun setOdometer(km: Double) {
        scope.launch {
            val current = trips.currentTrip.value
            val offset = if (current != null && current.source.isReal) current.distanceKm else 0.0
            dataStore.edit {
                it[Keys.baseKm] = km
                it[Keys.baseAtMs] = System.currentTimeMillis()
                it[Keys.offsetKm] = offset
                val s = vehicle.snapshot.value
                // Una lectura vieja sumaría de más: sin conexión, el contador se toma en la siguiente lectura.
                val counter = s.distanceSinceClearKm?.takeIf { c ->
                    s.source.isReal && !s.isStale(System.currentTimeMillis()) && c < CounterOdometer.SATURATED
                }
                it.setCounter(counter?.let { c -> CounterOdometer(km, c) })
            }
        }
    }

    fun markDone(item: MaintenanceItem, dateMs: Long, odometerKm: Double?) {
        scope.launch {
            dao.insertRecord(
                MaintenanceRecordEntity(item = item.name, dateMs = dateMs, odometerKm = odometerKm, cost = null, shop = null),
            )
            if (item == MaintenanceItem.OIL) dataStore.edit { it[Keys.hotSeconds] = 0L }
        }
    }

    fun deleteRecord(id: Long) {
        scope.launch { dao.deleteRecord(id) }
    }

    fun setInterval(item: MaintenanceItem, km: Int?, months: Int?) {
        scope.launch {
            val interval = MaintenanceInterval(km?.takeIf { it > 0 }, months?.takeIf { it > 0 })
            if (interval == item.defaultInterval) {
                dao.deleteInterval(item.name)
            } else {
                dao.upsertInterval(MaintenanceIntervalEntity(item.name, interval.km, interval.months))
            }
        }
    }

    fun resetInterval(item: MaintenanceItem) {
        scope.launch { dao.deleteInterval(item.name) }
    }

    /** Para pruebas manuales: el kilometraje actual o null. */
    suspend fun currentOdometer(): Double? = odometer.first().km

    private fun MaintenanceRecordEntity.toModel(): MaintenanceRecord? {
        val kind = MaintenanceItem.entries.firstOrNull { it.name == item } ?: return null
        return MaintenanceRecord(id, kind, dateMs, odometerKm)
    }

    private companion object {
        const val START_GAP_MS = 60_000L
    }
}
