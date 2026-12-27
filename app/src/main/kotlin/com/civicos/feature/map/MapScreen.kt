package com.civicos.feature.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.designsystem.CardShape
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.figureStyle
import com.civicos.core.model.MapFollow
import com.civicos.data.OSM_USER_AGENT
import com.civicos.feature.shell.VehicleUiState
import java.io.File
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.modules.OfflineTileProvider
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

private object MapPermissionState {
    /** Se pide el permiso una sola vez por arranque de la app. */
    var asked = false
}

/** Carpeta donde el usuario puede copiar mapas .mbtiles (Android/data/com.civicos.app/files/maps). */
fun offlineMapsDir(context: Context): File? = context.getExternalFilesDir("maps")?.also { it.mkdirs() }

private fun offlineMapFiles(context: Context): List<File> =
    offlineMapsDir(context)?.listFiles { f -> f.isFile && f.name.endsWith(".mbtiles", ignoreCase = true) }?.toList().orEmpty()

/**
 * Mapa: dónde estás y, en letra grande, en qué calle. Te sigue con una flecha y se acerca o
 * aleja según la velocidad. No da rutas. Sin internet usa lo que ya se había visto.
 */
@Composable
fun MapScreen(state: VehicleUiState, viewModel: MapViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val context = LocalContext.current
    val street by viewModel.street.collectAsStateWithLifecycle()
    var hasLocation by remember { mutableStateOf(hasLocationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasLocation = result.values.any { it }
    }
    val askPermission = { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    LaunchedEffect(Unit) {
        if (!hasLocation && !MapPermissionState.asked) {
            MapPermissionState.asked = true
            askPermission()
        }
    }
    val offlineFiles = remember { offlineMapFiles(context) }
    val locationOn = state.system.gpsEnabled
    var online by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            online = hasInternet(context)
            delay(3_000)
        }
    }

    Column(Modifier.fillMaxSize().clip(CardShape).background(colors.card)) {
        Row(
            Modifier.fillMaxWidth().height(128.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val s = street
            val name = (s as? StreetState.OnStreet)?.name
            val (title, detail) = when {
                !hasLocation -> "Falta el permiso de ubicación" to "Sin él no se puede saber en qué calle vas."
                !locationOn && s == StreetState.NoFix -> "La ubicación está apagada" to "Enciéndela en los ajustes del estéreo."
                s == StreetState.NoFix -> "Buscando señal de GPS" to "Tarda más bajo techo o entre edificios altos."
                s == StreetState.Loading -> "Buscando la calle" to null
                s == StreetState.NoStreets && !online -> "Sin internet" to "Esta zona todavía no está guardada. El nombre sale cuando haya conexión."
                s == StreetState.NoStreets -> "No se pudo cargar la calle" to "El servicio de mapas no contestó. Se vuelve a intentar solo."
                s == StreetState.NotOnStreet -> "Fuera de una calle" to null
                s == StreetState.Unnamed -> "Calle sin nombre" to "OpenStreetMap no tiene registrado cómo se llama."
                else -> name.orEmpty() to null
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title, color = if (name != null) colors.text else colors.secondaryText,
                    // Un nombre largo se achica y ocupa dos renglones antes que cortarse.
                    style = figureStyle(
                        when {
                            name == null -> 40.sp
                            name.length <= 24 -> 76.sp
                            name.length <= 32 -> 60.sp
                            else -> 46.sp
                        },
                    ),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (detail != null) Text(detail, color = colors.secondaryText, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!hasLocation) CivicButton("Permitir", onClick = askPermission, icon = Icons.Outlined.MyLocation)
        }
        // El mapa dibuja fuera de su marco: sin este recorte tapa el nombre de la calle.
        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            OsmMap(
                hasLocationPermission = hasLocation,
                offlineFiles = offlineFiles,
                dark = colors.isDark,
                onFix = viewModel::onLocation,
                modifier = Modifier.fillMaxSize(),
            )
            if (!online && offlineFiles.isEmpty()) {
                Text(
                    "Sin internet: sólo se ve lo que ya habías recorrido", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp).clip(RoundedCornerShape(8.dp))
                        .background(MapLabel).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            Text(
                "© OpenStreetMap contributors", color = Color.White, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.BottomEnd).background(MapLabel).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

private val MapLabel = Color(0xCC0B0C0F)

private fun hasInternet(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return runCatching {
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(false)
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
private fun OsmMap(
    hasLocationPermission: Boolean,
    offlineFiles: List<File>,
    dark: Boolean,
    onFix: (Location?) -> Unit,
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
                setTileSource(OSM_TILES)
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
    // De noche el mapa se oscurece para no deslumbrar.
    LaunchedEffect(dark) {
        mapView.overlayManager.tilesOverlay.setColorFilter(if (dark) NIGHT_FILTER else null)
        mapView.invalidate()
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
        // Cada segundo: ¿hay posición? y zoom según la velocidad real del GPS
        // (sin GPS no hay marcador ni se inventa la velocidad).
        while (true) {
            val fix = overlay?.lastFix
            onFix(fix)
            if (fix != null) {
                val target = MapFollow.zoomForSpeed(if (fix.hasSpeed()) fix.speed * 3.6 else null)
                if (MapFollow.shouldChangeZoom(mapView.zoomLevelDouble, target)) {
                    // Sin animación: el seguimiento GPS anima el centro y cortaría la animación del zoom.
                    mapView.controller.setZoom(target)
                }
                // Si el mapa se movió por algo, vuelve a seguirte.
                if (overlay?.isFollowLocationEnabled == false) overlay?.enableFollowLocation()
            }
            delay(1_000)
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
    config.userAgentValue = OSM_USER_AGENT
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

/** Dirección oficial de los mosaicos, según la política de uso de OpenStreetMap. */
private val OSM_TILES = XYTileSource(
    "Mapnik", 0, 19, 256, ".png", arrayOf("https://tile.openstreetmap.org/"), "© OpenStreetMap contributors",
)

/** Mapa de noche: casi sin color, invertido y un poco azul, para que resalten las calles y la flecha. */
private val NIGHT_FILTER = ColorMatrixColorFilter(
    ColorMatrix().apply {
        setSaturation(0.25f)
        postConcat(
            ColorMatrix(
                floatArrayOf(
                    -1.05f, 0f, 0f, 0f, 275f,
                    0f, -1.05f, 0f, 0f, 283f,
                    0f, 0f, -1.05f, 0f, 296f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    },
)

/** Zoom inicial sin GPS (vista del pueblo). */
private const val START_ZOOM = 15.0
private const val TILE_SCALE = 1.2f
/** Centro inicial mientras no hay GPS: Huetamo, Michoacán (sin marcador de posición). */
private val DEFAULT_CENTER = GeoPoint(18.6347, -100.8936)
