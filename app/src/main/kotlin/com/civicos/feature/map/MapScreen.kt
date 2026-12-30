package com.civicos.feature.map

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.civicos.core.designsystem.CardShape
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.figureStyle
import com.civicos.feature.shell.VehicleUiState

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
    val feed = rememberMapFeed(viewModel, state.system.gpsEnabled)
    LaunchedEffect(Unit) {
        if (!feed.hasLocation && !MapPermissionState.asked) {
            MapPermissionState.asked = true
            feed.askPermission()
        }
    }

    Column(Modifier.fillMaxSize().clip(CardShape).background(colors.card)) {
        Row(
            Modifier.fillMaxWidth().height(128.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val name = feed.streetName
            Column(Modifier.weight(1f)) {
                Text(
                    feed.title, color = if (name != null) colors.text else colors.secondaryText,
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
                if (feed.detail != null) Text(feed.detail, color = colors.secondaryText, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!feed.hasLocation) CivicButton("Permitir", onClick = feed.askPermission, icon = Icons.Outlined.MyLocation)
        }
        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            NavMap(
                fix = feed.fix,
                scene = feed.scene,
                streetName = feed.streetName,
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
