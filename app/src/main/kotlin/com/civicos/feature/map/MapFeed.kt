package com.civicos.feature.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Lo que muestran la pantalla del mapa y la tarjeta de Inicio. */
class MapFeed(
    val hasLocation: Boolean,
    /** Última posición, o null si ya es vieja. */
    val fix: MapFix?,
    val scene: RoadScene?,
    /** Calle donde vas, o null si no se sabe. */
    val streetName: String?,
    /** Nombre de la calle o por qué no se puede decir. */
    val title: String,
    val detail: String?,
    val askPermission: () -> Unit,
)

/** Sigue al auto mientras quien lo llama está en pantalla. No pide el permiso por su cuenta. */
@Composable
fun rememberMapFeed(viewModel: MapViewModel, gpsEnabled: Boolean): MapFeed {
    val context = LocalContext.current
    val street by viewModel.street.collectAsStateWithLifecycle()
    val fix by viewModel.fix.collectAsStateWithLifecycle()
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    var hasLocation by remember { mutableStateOf(hasLocationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasLocation = result.values.any { it }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(hasLocation) {
        if (hasLocation) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.follow() }
    }
    var online by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            online = hasInternet(context)
            delay(3_000)
        }
    }
    val s = street
    val name = (s as? StreetState.OnStreet)?.name
    val (title, detail) = when {
        !hasLocation -> "Falta el permiso de ubicación" to "Sin él no se puede saber en qué calle vas."
        !gpsEnabled && s == StreetState.NoFix -> "La ubicación está apagada" to "Enciéndela en los ajustes del estéreo."
        s == StreetState.NoFix -> "Buscando señal de GPS" to "Tarda más bajo techo o entre edificios altos."
        s == StreetState.Loading -> "Buscando la calle" to null
        s == StreetState.NoStreets && !online -> "Sin internet" to "El mapa guardado es el de Michoacán. Aquí el nombre sale cuando haya conexión."
        s == StreetState.NoStreets -> "No se pudo cargar la calle" to "El servicio de mapas no contestó. Se vuelve a intentar solo."
        s == StreetState.NotOnStreet -> "Fuera de una calle" to null
        s == StreetState.Unnamed -> "Calle sin nombre" to "OpenStreetMap no tiene registrado cómo se llama."
        else -> name.orEmpty() to null
    }
    return MapFeed(
        hasLocation, fix.takeIf { s != StreetState.NoFix }, scene, name, title, detail,
        askPermission = { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
    )
}

private fun hasInternet(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return runCatching {
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(false)
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
