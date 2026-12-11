package com.civicos.feature.dashboard

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
 * Tarjeta de navegación con mapa de OpenStreetMap (osmdroid) y la posición
 * GPS. El mapa no recibe toques: tocar la tarjeta abre Maps o Waze.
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
                            else -> "Toca para abrir"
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
            controller.setZoom(DEFAULT_ZOOM)
            controller.setCenter(DEFAULT_CENTER)
        }
    }
    var overlay by remember { mutableStateOf<MyLocationNewOverlay?>(null) }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission && overlay == null) {
            val o = MyLocationNewOverlay(GpsMyLocationProvider(context), mapView).apply {
                enableMyLocation()
                enableFollowLocation()
            }
            mapView.overlays.add(o)
            overlay = o
        }
        // Revisa cada 3 s si ya hay posición (no se inventa: sin GPS no hay marcador).
        while (true) {
            onFixChanged(overlay?.myLocation != null)
            delay(3_000)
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

private const val DEFAULT_ZOOM = 15.0
/** Centro inicial mientras no hay GPS: Huetamo, Michoacán (sin marcador de posición). */
private val DEFAULT_CENTER = GeoPoint(18.6347, -100.8936)
