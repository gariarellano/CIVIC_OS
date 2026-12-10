package com.civicos.data

import com.civicos.core.common.ApplicationScope
import com.civicos.core.database.TripDao
import com.civicos.core.database.TripEntity
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.FuelEconomy
import com.civicos.core.model.TripStats
import com.civicos.core.model.TripTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registra viajes automáticamente a partir de los datos del vehículo y los
 * guarda en Room. Los viajes del simulador se marcan como simulados.
 */
@Singleton
class TripRecorder @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val vehicle: VehicleRepository,
    private val tripDao: TripDao,
) {
    private val tracker = TripTracker()
    private val lock = Mutex()

    private val _currentTrip = MutableStateFlow<TripStats?>(null)
    val currentTrip: StateFlow<TripStats?> = _currentTrip.asStateFlow()

    val trips: StateFlow<List<TripEntity>> = tripDao.observeRecent()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /**
     * Consumo personal (L/100 km) a partir de los viajes guardados de la misma
     * fuente de datos más el viaje en curso. Requiere al menos
     * [MIN_KM_FOR_PERSONAL] km con datos de combustible.
     */
    val personalLitersPer100Km: StateFlow<Double?> = combine(trips, currentTrip, vehicle.snapshot.map { it.source }.distinctUntilChanged()) { saved, current, source ->
        computePersonal(saved, current, source)
    }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private fun computePersonal(saved: List<TripEntity>, current: TripStats?, source: DataSourceType): Double? {
        if (source == DataSourceType.NONE) return null
        var km = 0.0
        var liters = 0.0
        saved.filter { it.source == source.name && it.fuelLiters != null }.take(30).forEach {
            km += it.distanceKm
            liters += it.fuelLiters ?: 0.0
        }
        val active = current?.takeIf { it.source == source }
        val activeFuel = active?.fuelLiters
        if (active != null && activeFuel != null) {
            km += active.distanceKm
            liters += activeFuel
        }
        if (km < MIN_KM_FOR_PERSONAL) return null
        return FuelEconomy.kmPerLiterToLitersPer100Km(FuelEconomy.averageKmPerLiter(km, liters))
    }

    init {
        scope.launch {
            vehicle.snapshot.collect { s ->
                val finished = lock.withLock {
                    val done = tracker.onSnapshot(s)
                    _currentTrip.value = tracker.current
                    done
                }
                finished?.let { save(it) }
            }
        }
        scope.launch {
            while (isActive) {
                delay(TICK_MS)
                val finished = lock.withLock {
                    val done = tracker.onTick(System.currentTimeMillis())
                    _currentTrip.value = tracker.current
                    done
                }
                finished?.let { save(it) }
            }
        }
    }

    private suspend fun save(trip: TripStats) {
        tripDao.insert(
            TripEntity(
                startMs = trip.startMs,
                endMs = trip.endMs,
                distanceKm = trip.distanceKm,
                fuelLiters = trip.fuelLiters,
                movingMs = trip.movingMs,
                idleMs = trip.idleMs,
                maxSpeedKmh = trip.maxSpeedKmh,
                source = trip.source.name,
                simulated = trip.source.isSimulated,
            ),
        )
    }

    /** Termina el viaje en curso ahora mismo (botón "Terminar viaje"). */
    fun finishCurrentTrip() {
        scope.launch {
            val finished = lock.withLock {
                val done = tracker.close()
                _currentTrip.value = null
                done
            }
            finished?.let { save(it) }
        }
    }

    fun deleteTrip(id: Long) {
        scope.launch { tripDao.delete(id) }
    }

    fun deleteSimulatedTrips() {
        scope.launch { tripDao.deleteSimulated() }
    }

    companion object {
        private const val TICK_MS = 5_000L
        const val MIN_KM_FOR_PERSONAL = 20.0
    }
}
