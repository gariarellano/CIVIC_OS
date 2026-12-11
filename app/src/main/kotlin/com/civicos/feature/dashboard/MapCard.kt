package com.civicos.feature.dashboard

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.model.MapFollow
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.modules.OfflineTileProvider
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File

/** Origen de los mosaicos del mapa. */
private enum class MapMode(val label: String) {
    /** Archivos .mbtiles copiados al estéreo: funciona sin internet. */
    OFFLINE_FILES("Mapa sin conexión"),
    /** OpenStreetMap: guarda lo que ves para usarlo después sin internet. */
    CACHED_ONLINE("Mapa guardado al navegar"),
}

private object MapPermissionState {
    /** Se pide el permiso una sola vez por arranque de la app. */
    var asked = false
}

/** Carpeta donde el usuario puede copiar mapas .mbtiles (Android/data/com.civicos.app/files/maps). */
fun offlineMapsDir(context: Context): File? = context.getExternalFilesDir("maps")?.also { it.mkdirs() }

private fun offlineMapFiles(context: Context): List<File> =
    offlineMapsDir(context)?.listFiles { f -> f.isFile && f.name.endsWith(".mbtiles", ignoreCase = true) }?.toList().orEmpty()

/**
 * Tarjeta de navegación con mapa de OpenStreetMap (osmdroid) en tiempo real:
 * te sigue con una flecha que gira según tu rumbo y se acerca o aleja según la
 * velocidad. Sin internet usa los mapas guardados o los .mbtiles copiados.
 * El mapa no recibe toques: tocar la tarjeta abre Maps o Waze.
 */
@Composable
fun MapCard(onClick: () -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val context = LocalContext.current
    var hasLocation by remember { mutableStateOf(hasLocationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasLocation = result.values.any { it }
    }
    LaunchedEffect(Unit) {
        if (!hasLocation && !MapPermissionState.asked) {
            MapPermissionState.asked = true
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    var hasFix by remember { mutableStateOf(false) }
    val offlineFiles = remember { offlineMapFiles(context) }
    val mode = if (offlineFiles.isNotEmpty()) MapMode.OFFLINE_FILES else MapMode.CACHED_ONLINE

    CivicCard(modifier, padding = 0.dp) {
        Box(Modifier.fillMaxSize()) {
            OsmMap(
                hasLocationPermission = hasLocation,
                offlineFiles = offlineFiles,
                onFixChanged = { hasFix = it },
                modifier = Modifier.fillMaxSize(),
            )
            // Capa transparente encima: toda la tarjeta abre la app de navegación.
            Box(Modifier.fillMaxSize().clickable(onClick = onClick))
            Row(
                Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC0B0C0F)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Navigation, null, tint = colors.accent, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Navegación", color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            !hasLocation -> "Sin permiso de ubicación"
                            !hasFix -> "Buscando GPS…"
                            else -> "Te sigo · toca para abrir"
                        },
                        color = colors.secondaryText, fontSize = 14.sp,
                    )
                }
            }
            Text(
                mode.label + " · © OpenStreetMap",
                color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomEnd).background(Color(0x99000000)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
private fun OsmMap(
    hasLocationPermission: Boolean,
    offlineFiles: List<File>,
    onFixChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember {
        configureOsmdroid(context)
        MapView(context).apply {
            if (offlineFiles.isNotEmpty()) {
                // Mapas .mbtiles locales: nunca se usa internet.
                setTileProvider(OfflineTileProvider(SimpleRegisterReceiver(context), offlineFiles.toTypedArray()))
                setTileSource(XYTileSource("mbtiles", 0, 19, 256, ".png", arrayOf()))
                setUseDataConnection(false)
            } else {
                setTileSource(TileSourceFactory.MAPNIK)
            }
            setMultiTouchControls(false)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            // Letras de calles un poco más grandes para leerlas en la pantalla de 720.
            tilesScaleFactor = TILE_SCALE
            controller.setZoom(START_ZOOM)
            controller.setCenter(DEFAULT_CENTER)
        }
    }
    var overlay by remember { mutableStateOf<MyLocationNewOverlay?>(null) }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission && overlay == null) {
            val density = context.resources.displayMetrics.density
            val o = MyLocationNewOverlay(HeadingLocationProvider(context), mapView).apply {
                setPersonIcon(dotBitmap(density))
                setDirectionIcon(arrowBitmap(density))
                setPersonAnchor(0.5f, 0.5f)
                setDirectionAnchor(0.5f, 0.5f)
                enableMyLocation()
                enableFollowLocation()
                runOnFirstFix { mapView.post { mapView.controller.setZoom(MapFollow.DEFAULT_ZOOM) } }
            }
            mapView.overlays.add(o)
            overlay = o
        }
        // Cada 2 s: ¿hay posición? y zoom según la velocidad real del GPS
        // (sin GPS no hay marcador ni se inventa la velocidad).
        while (true) {
            val fix = overlay?.lastFix
            onFixChanged(fix != null)
            if (fix != null) {
                val target = MapFollow.zoomForSpeed(if (fix.hasSpeed()) fix.speed * 3.6 else null)
                if (MapFollow.shouldChangeZoom(mapView.zoomLevelDouble, target)) {
                    // Sin animación: el seguimiento GPS anima el centro y cortaría la animación del zoom.
                    mapView.controller.setZoom(target)
                }
                // Si el mapa se movió por algo, vuelve a seguirte.
                if (overlay?.isFollowLocationEnabled == false) overlay?.enableFollowLocation()
            }
            delay(2_000)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    mapView.onResume()
                    overlay?.enableMyLocation()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    overlay?.disableMyLocation()
                    mapView.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            overlay?.disableMyLocation()
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    config.userAgentValue = context.packageName
    val base = File(context.filesDir, "osmdroid")
    config.osmdroidBasePath = base
    config.osmdroidTileCache = File(base, "tiles")
    // Caché acotada para la memoria del estéreo.
    config.tileFileSystemCacheMaxBytes = 300L * 1024 * 1024
    config.tileFileSystemCacheTrimBytes = 250L * 1024 * 1024
}

/**
 * Proveedor GPS que completa rumbo y velocidad con posiciones reales seguidas
 * cuando el receptor no los manda (o manda 0 aunque te estés moviendo). Parado
 * conserva el último rumbo para que la flecha no baile.
 */
private class HeadingLocationProvider(context: Context) : GpsMyLocationProvider(context) {
    /** Última posición recibida: para la velocidad. */
    private var last: Location? = null
    /** Última posición a 5 m o más: para el rumbo (evita el ruido del GPS). */
    private var anchor: Location? = null
    private var lastBearing: Float? = null

    init {
        locationUpdateMinTime = 1_000
        locationUpdateMinDistance = 0f
    }

    override fun onLocationChanged(location: Location) {
        // Copia sin rumbo: sólo se pone uno si es confiable (del GPS o calculado).
        val loc = Location(location.provider).apply {
            latitude = location.latitude
            longitude = location.longitude
            time = location.time
            elapsedRealtimeNanos = location.elapsedRealtimeNanos
            if (location.hasAccuracy()) accuracy = location.accuracy
            if (location.hasAltitude()) altitude = location.altitude
            if (location.hasSpeed()) speed = location.speed
        }
        val gpsSpeed = if (loc.hasSpeed()) loc.speed.toDouble() else null
        val derivedSpeed = last?.let { prev ->
            val dtS = (loc.time - prev.time) / 1000.0
            if (dtS in 0.5..10.0) MapFollow.distanceMeters(prev.latitude, prev.longitude, loc.latitude, loc.longitude) / dtS else null
        }
        val speed = MapFollow.effectiveSpeed(gpsSpeed, derivedSpeed)
        val gpsHeadingUsable = gpsSpeed != null && gpsSpeed >= MapFollow.MIN_SPEED_FOR_BEARING && location.hasBearing()
        if (gpsHeadingUsable) loc.bearing = location.bearing
        if (speed != null) loc.speed = speed.toFloat()
        val moving = speed != null && speed >= MapFollow.MIN_SPEED_FOR_BEARING
        val a = anchor
        if (moving && !gpsHeadingUsable && a != null &&
            MapFollow.distanceMeters(a.latitude, a.longitude, loc.latitude, loc.longitude) >= 5.0
        ) {
            loc.bearing = MapFollow.bearingDegrees(a.latitude, a.longitude, loc.latitude, loc.longitude).toFloat()
        } else if (!gpsHeadingUsable) {
            lastBearing?.let { loc.bearing = it }
        }
        if (moving && loc.hasBearing()) lastBearing = loc.bearing
        last = loc
        if (a == null || MapFollow.distanceMeters(a.latitude, a.longitude, loc.latitude, loc.longitude) >= 5.0) anchor = loc
        super.onLocationChanged(loc)
    }
}

/** Flecha de navegación azul con borde blanco, apuntando hacia arriba (norte). */
private fun arrowBitmap(density: Float): Bitmap {
    val size = (44 * density).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val s = size.toFloat()
    val path = AndroidPath().apply {
        moveTo(s * 0.5f, s * 0.08f)
        lineTo(s * 0.86f, s * 0.9f)
        lineTo(s * 0.5f, s * 0.7f)
        lineTo(s * 0.14f, s * 0.9f)
        close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.style = Paint.Style.FILL
    paint.color = 0xFF2F80ED.toInt()
    c.drawPath(path, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 3 * density
    paint.strokeJoin = Paint.Join.ROUND
    paint.color = 0xFFFFFFFF.toInt()
    c.drawPath(path, paint)
    return bmp
}

/** Punto azul cuando todavía no se conoce el rumbo. */
private fun dotBitmap(density: Float): Bitmap {
    val size = (30 * density).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val r = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xFFFFFFFF.toInt()
    c.drawCircle(r, r, r - density, paint)
    paint.color = 0xFF2F80ED.toInt()
    c.drawCircle(r, r, r - 4 * density, paint)
    return bmp
}

/** Zoom inicial sin GPS (vista del pueblo). */
private const val START_ZOOM = 15.0
private const val TILE_SCALE = 1.2f
/** Centro inicial mientras no hay GPS: Huetamo, Michoacán (sin marcador de posición). */
private val DEFAULT_CENTER = GeoPoint(18.6347, -100.8936)
