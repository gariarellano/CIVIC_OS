package com.civicos.feature.dashboard

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.contentOn
import com.civicos.core.designsystem.figureStyle
import com.civicos.core.designsystem.glassPanel
import com.civicos.core.designsystem.rememberBlink
import com.civicos.core.model.DistanceUnit
import com.civicos.core.model.TripStats
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.shell.Routes
import com.civicos.launcher.DockShortcut
import com.civicos.launcher.InstalledApp

/**
 * Viaje en curso. Si hay algo que decir (alerta, servicio, escáner sin conectar), el aviso ocupa
 * el lugar del título y el viaje sigue debajo.
 */
@Composable
fun TripCard(
    trip: TripStats?,
    distanceUnit: DistanceUnit,
    notice: HomeNotice?,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CivicTheme.colors
    val missing = colors.secondaryText
    Column(
        modifier.glassPanel(colors, neon = true).clickable { onOpenRoute(Routes.TRIPS) }.padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (notice != null) {
            val blink = rememberBlink(notice.critical)
            Row(
                Modifier.fillMaxWidth().graphicsLayer { alpha = blink }.clip(RoundedCornerShape(10.dp)).background(notice.tint)
                    .clickable { onOpenRoute(notice.route) }.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    notice.text, color = contentOn(notice.tint), fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Icon(Icons.Outlined.ChevronRight, null, tint = contentOn(notice.tint), modifier = Modifier.size(26.dp))
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Route, null, tint = colors.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text(if (trip == null) "Sin viaje en curso" else "Este viaje", color = colors.text, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            val km = trip?.let { UnitFormatter.convertDistance(it.distanceKm, distanceUnit) }
            TripFigure(UnitFormatter.decimal(km), distanceUnit.symbol, "Recorrido", if (km == null) missing else colors.text)
            val economy = trip?.averageKmPerLiter
            TripFigure(
                UnitFormatter.economy(economy, distanceUnit), UnitFormatter.economyUnit(distanceUnit), "Promedio",
                if (economy == null) missing else colors.text,
            )
        }
    }
}

@Composable
private fun RowScope.TripFigure(value: String, unit: String, label: String, color: Color) {
    val colors = CivicTheme.colors
    Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = color, style = figureStyle(42.sp), maxLines = 1)
            if (value != UnitFormatter.NOT_AVAILABLE) {
                Text(unit, color = colors.secondaryText, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp, bottom = 5.dp))
            }
        }
        Text(label, color = colors.secondaryText, fontSize = 17.sp, maxLines = 1)
    }
}

/** Lo más urgente que hay que decir en Inicio y a dónde lleva. */
data class HomeNotice(val text: String, val tint: Color, val route: String, val critical: Boolean)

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
                        Modifier.weight(1f).fillMaxHeight().glassPanel(colors, neon = true)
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
