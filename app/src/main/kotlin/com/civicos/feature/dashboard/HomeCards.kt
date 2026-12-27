package com.civicos.feature.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CardShape
import com.civicos.core.designsystem.CivicPalette
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.figureStyle
import com.civicos.launcher.DockShortcut
import com.civicos.launcher.InstalledApp
import kotlinx.coroutines.delay

/** Placa inclinada hacia adelante: sólo Sport usa esta forma. */
private val LeaningShape = GenericShape { size, _ ->
    val lean = size.height * 0.16f
    moveTo(lean, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - lean, size.height)
    lineTo(0f, size.height)
    close()
}

/**
 * Entrada a Sport. En Confort es lo único rojo de la pantalla; ya en Sport se
 * invierte a blanco con letras rojas.
 */
@Composable
fun SportSlab(sportOn: Boolean, onSportChange: (Boolean) -> Unit, parked: Boolean, onOpenDashboard: () -> Unit, modifier: Modifier = Modifier) {
    val fill = if (sportOn) CivicPalette.ChampionshipWhite else CivicPalette.SportRed
    val ink = if (sportOn) CivicPalette.SportRed else Color.White
    // Un destello la cruza de vez en cuando, sólo con el auto parado.
    val flash = remember { Animatable(0f) }
    if (parked && LocalAnimationsEnabled.current) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(5_000)
                flash.snapTo(0f)
                flash.animateTo(1f, tween(900, easing = LinearEasing))
            }
        }
    }
    Row(
        modifier.clip(LeaningShape).background(fill).drawBehind {
            val p = flash.value
            if (p <= 0f || p >= 1f) return@drawBehind
            val lean = size.height * 0.16f
            // Tres flechas que avanzan hacia el frente.
            for (i in 0..2) {
                val x = (size.width + size.height) * p - size.height + i * size.height * 0.34f
                val chevron = Path().apply {
                    moveTo(x + lean, 0f)
                    lineTo(x + lean + size.height * 0.3f, size.height / 2)
                    lineTo(x + lean, size.height)
                }
                drawPath(chevron, ink.copy(alpha = 0.10f + 0.06f * i), style = Stroke(16.dp.toPx()))
            }
        }.clickable { onSportChange(!sportOn) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(start = 44.dp)) {
            Text("Sport", color = ink, style = figureStyle(76.sp).copy(fontStyle = FontStyle.Italic), maxLines = 1)
            Text(
                if (sportOn) "Encendido. Toca para volver a Confort" else "Toca para encenderlo",
                color = ink, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 2,
            )
        }
        Column(
            Modifier.fillMaxHeight().clickable(onClick = onOpenDashboard).padding(start = 16.dp, end = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Outlined.Speed, null, tint = ink, modifier = Modifier.size(42.dp))
            Text("Turbo", color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Accesos a otras apps. Mantén presionado uno para cambiar su app. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesRow(
    shortcuts: List<DockShortcut>,
    iconFor: (DockShortcut) -> InstalledApp?,
    onOpen: (DockShortcut) -> Unit,
    onLongPress: (DockShortcut) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CivicTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        shortcuts.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { shortcut ->
                    val bitmap = iconFor(shortcut)?.icon
                    Row(
                        Modifier.weight(1f).fillMaxHeight().clip(CardShape).background(colors.card)
                            .combinedClickable(onClick = { onOpen(shortcut) }, onLongClick = { onLongPress(shortcut) })
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (bitmap != null) {
                            Image(bitmap, contentDescription = null, modifier = Modifier.size(36.dp))
                        } else {
                            Icon(shortcut.fallbackIcon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(
                            shortcut.label, color = colors.text, fontSize = 17.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
