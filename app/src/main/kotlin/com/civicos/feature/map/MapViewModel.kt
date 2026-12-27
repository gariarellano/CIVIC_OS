package com.civicos.feature.map

import android.location.Location
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.model.HeadingTracker
import com.civicos.core.model.RoadKind
import com.civicos.core.model.StreetCell
import com.civicos.core.model.StreetMatcher
import com.civicos.core.model.StreetWay
import com.civicos.data.LocationSource
import com.civicos.data.StreetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

/** Calle lista para dibujar: metros desde el origen de su [RoadScene]. */
class RoadLine(val name: String?, val kind: RoadKind, val xs: FloatArray, val ys: FloatArray) {
    val left = xs.min()
    val right = xs.max()
    val bottom = ys.min()
    val top = ys.max()
}

/** Calles alrededor del auto, en metros desde ([lat0], [lon0]). */
class RoadScene(val lat0: Double, val lon0: Double, val roads: List<RoadLine>) {
    private val mLon = METERS_PER_DEGREE * cos(Math.toRadians(lat0))
    fun east(lon: Double): Double = (lon - lon0) * mLon
    fun north(lat: Double): Double = (lat - lat0) * METERS_PER_DEGREE

    companion object {
        const val METERS_PER_DEGREE = 111_320.0
    }
}

/** Posición con su rumbo ya filtrado. [bearingDeg] es null hasta que el auto se mueve. */
data class MapFix(val lat: Double, val lon: Double, val speedMs: Double?, val bearingDeg: Double?, val moving: Boolean, val accuracyM: Double?)

@HiltViewModel
class MapViewModel @Inject constructor(
    private val streets: StreetRepository,
    private val location: LocationSource,
) : ViewModel() {
    private val matcher = StreetMatcher()
    private val heading = HeadingTracker()
    private val _street = MutableStateFlow<StreetState>(StreetState.NoFix)
    val street: StateFlow<StreetState> = _street.asStateFlow()
    private val _fix = MutableStateFlow<MapFix?>(null)
    val fix: StateFlow<MapFix?> = _fix.asStateFlow()
    private val _scene = MutableStateFlow<RoadScene?>(null)
    val scene: StateFlow<RoadScene?> = _scene.asStateFlow()

    private var fixNanos = 0L
    private var ways: List<StreetWay> = emptyList()
    private var loadedCell: StreetCell? = null
    /** Cuadros cuyas calles sí se tienen; en los demás no se afirma nada. */
    private var covered: Set<StreetCell> = emptySet()
    private var loading: Job? = null
    /** Último cuadro que no se pudo bajar: se sigue intentando, pero ya se avisa. */
    private var unavailable: StreetCell? = null

    /** Sigue al auto mientras el mapa está en pantalla. */
    suspend fun follow() = coroutineScope {
        launch {
            while (true) {
                if (SystemClock.elapsedRealtimeNanos() - fixNanos > MAX_FIX_AGE_NANOS) _street.value = StreetState.NoFix
                delay(1_000)
            }
        }
        location.updates().collect(::onLocation)
    }

    private suspend fun onLocation(l: Location) {
        fixNanos = l.elapsedRealtimeNanos
        val motion = heading.update(
            l.latitude, l.longitude, l.elapsedRealtimeNanos / 1_000_000,
            if (l.hasSpeed()) l.speed.toDouble() else null, if (l.hasBearing()) l.bearing.toDouble() else null,
        )
        val fix = MapFix(
            l.latitude, l.longitude, motion.speedMs, motion.bearingDeg, motion.moving,
            if (l.hasAccuracy()) l.accuracy.toDouble() else null,
        )
        _fix.value = fix
        val cell = StreetCell.of(fix.lat, fix.lon)
        if (cell != loadedCell && loading?.isActive != true) {
            loading = viewModelScope.launch { load(cell) }
        }
        updateStreet(fix)
    }

    /** También se llama al terminar de cargar: parado puede no llegar otra ubicación. */
    private suspend fun updateStreet(fix: MapFix) {
        val cell = StreetCell.of(fix.lat, fix.lon)
        val known = ways
        _street.value = when {
            cell !in covered -> if (cell == unavailable) StreetState.NoStreets else StreetState.Loading
            else -> {
                val way = withContext(Dispatchers.Default) {
                    matcher.match(known, fix.lat, fix.lon, if (fix.moving) fix.bearingDeg else null, fix.accuracyM)
                }
                when {
                    way == null -> StreetState.NotOnStreet
                    way.name == null -> StreetState.Unnamed
                    else -> StreetState.OnStreet(way.name!!)
                }
            }
        }
    }

    /** Primero el cuadro donde vas y luego los ocho de alrededor. */
    private suspend fun load(cell: StreetCell) {
        val own = streets.streets(cell)
        if (own == null) {
            unavailable = cell
            refreshStreet()
            return
        }
        unavailable = null
        val around = linkedMapOf(cell to own)
        // Sin los vecinos ya se puede decir la calle; con ellos el mapa se ve completo.
        if (cell !in covered) show(cell, around)
        for (row in -1..1) for (col in -1..1) {
            val next = StreetCell(cell.row + row, cell.col + col)
            if (next != cell) streets.streets(next)?.let { around[next] = it }
        }
        show(cell, around)
    }

    private suspend fun show(cell: StreetCell, parts: Map<StreetCell, List<StreetWay>>) {
        val all = parts.values.flatten()
        val cells = parts.keys.toSet()
        val scene = withContext(Dispatchers.Default) {
            val s = RoadScene(cell.south, cell.west, emptyList())
            RoadScene(
                cell.south, cell.west,
                all.map { w ->
                    RoadLine(
                        w.name, w.kind,
                        FloatArray(w.lons.size) { s.east(w.lons[it]).toFloat() },
                        FloatArray(w.lats.size) { s.north(w.lats[it]).toFloat() },
                    )
                },
            )
        }
        ways = all
        loadedCell = cell
        covered = cells
        _scene.value = scene
        refreshStreet()
    }

    private suspend fun refreshStreet() {
        if (_street.value == StreetState.Loading) _fix.value?.let { updateStreet(it) }
    }

    private companion object {
        const val MAX_FIX_AGE_NANOS = 10_000_000_000L
    }
}
