package com.civicos.feature.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.glassPanel

/** Mapa en vivo de Inicio, con la calle donde vas. Al tocarlo se abre en grande. */
@Composable
fun MapCard(viewModel: MapViewModel, gpsEnabled: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    val feed = rememberMapFeed(viewModel, gpsEnabled)
    val ground = if (colors.isDark) colors.surface else colors.cardElevated
    Box(modifier.glassPanel(colors, neon = true).clickable { if (feed.hasLocation) onOpen() else feed.askPermission() }) {
        if (feed.fix != null) {
            // Todo el mapa a menor escala: cabe más terreno sin que la flecha lo tape.
            val density = LocalDensity.current
            val small = remember(density) { Density(density.density * MAP_SCALE, density.fontScale) }
            CompositionLocalProvider(LocalDensity provides small) {
                NavMap(
                    fix = feed.fix, scene = feed.scene, streetName = feed.streetName,
                    // Capa propia: al moverse el mapa no se vuelve a dibujar el resto de Inicio.
                    modifier = Modifier.fillMaxSize().graphicsLayer { clip = true },
                    labelSize = 25.sp, frameDelayMs = 60L,
                    // Los nombres empiezan debajo del título.
                    labelsFrom = 0.26f,
                )
            }
            Text(
                "© OpenStreetMap", color = colors.secondaryText, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomEnd).background(ground.copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(0f to ground.copy(alpha = 0.95f), 0.6f to ground.copy(alpha = 0.8f), 1f to Color.Transparent))
                // A la derecha queda libre la aguja del norte.
                .padding(start = 16.dp, end = 52.dp, top = 10.dp, bottom = 14.dp),
        ) {
            Text(
                feed.title, color = if (feed.streetName != null) colors.text else colors.secondaryText,
                fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (feed.fix == null) {
                val detail = if (feed.hasLocation) feed.detail else "Toca aquí para permitirlo y ver el mapa."
                if (detail != null) Text(detail, color = colors.secondaryText, fontSize = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private const val MAP_SCALE = 0.6f
