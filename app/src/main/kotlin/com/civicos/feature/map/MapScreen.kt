package com.civicos.feature.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.civicos.core.designsystem.CardShape
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.figureStyle
import com.civicos.feature.shell.VehicleUiState
import kotlinx.coroutines.delay

private object MapPermissionState {
    /** Se pide el permiso una sola vez por arranque de la app. */
    var asked = false
}

/**
 * Mapa: dónde estás y, en letra grande, en qué calle. El auto siempre ve al frente y el mapa
 * gira debajo. No da rutas. En Michoacán funciona sin internet.
 */
@Composable
fun MapScreen(state: VehicleUiState, viewModel: MapViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val context = LocalContext.current
    val street by viewModel.street.collectAsStateWithLifecycle()
    val fix by viewModel.fix.collectAsStateWithLifecycle()
    val scene by viewModel.scene.collectAsStateWithLifecycle()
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
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(hasLocation) {
        if (hasLocation) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.follow() }
    }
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
                s == StreetState.NoStreets && !online -> "Sin internet" to "El mapa guardado es el de Michoacán. Aquí el nombre sale cuando haya conexión."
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
        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            NavMap(
                fix = fix.takeIf { street != StreetState.NoFix },
                scene = scene,
                streetName = (street as? StreetState.OnStreet)?.name,
                modifier = Modifier.fillMaxSize(),
            )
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
