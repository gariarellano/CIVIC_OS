package com.civicos.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicPalette
import com.civicos.core.designsystem.CivicTheme

/** Ancho del menú lateral compacto (ícono arriba, nombre abajo). */
val NavRailWidth = 112.dp

/**
 * Menú lateral compacto: seis secciones arriba y Ajustes al fondo.
 * Sport siempre resalta en rojo, aunque no esté elegido, porque es el modo protagonista.
 */
@Composable
fun NavRail(selected: RailDestination, onSelect: (RailDestination) -> Unit, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    Column(
        modifier
            .width(NavRailWidth)
            .fillMaxHeight()
            .background(colors.surface)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailDestination.entries.filter { it != RailDestination.SETTINGS }.forEach { d ->
            RailItem(d, d == selected, onSelect, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        RailItem(RailDestination.SETTINGS, selected == RailDestination.SETTINGS, onSelect, Modifier.height(78.dp))
    }
}

@Composable
private fun RailItem(d: RailDestination, isSelected: Boolean, onSelect: (RailDestination) -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val isSport = d == RailDestination.SPORT
    // El rojo de Sport no cambia con el modo de manejo: invita a entrar.
    val sportRed = CivicPalette.Primary
    val tint = when {
        isSelected -> Color.White
        isSport -> sportRed
        else -> colors.secondaryText
    }
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    isSelected && isSport -> sportRed.copy(alpha = 0.9f)
                    isSelected -> colors.cardElevated
                    else -> Color.Transparent
                },
            )
            .then(if (isSport && !isSelected) Modifier.border(1.dp, sportRed.copy(alpha = 0.35f), shape) else Modifier)
            .clickable { onSelect(d) },
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected && !isSport) {
            Box(
                Modifier.align(Alignment.CenterStart).width(4.dp).fillMaxHeight(0.5f)
                    .clip(RoundedCornerShape(50)).background(colors.primary),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(d.icon, contentDescription = null, tint = tint, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                d.label,
                color = tint,
                fontSize = 17.sp,
                fontWeight = if (isSelected || isSport) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
        if (isSport && !isSelected) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = 10.dp).size(9.dp)
                    .shadow(6.dp, CircleShape, ambientColor = sportRed, spotColor = sportRed)
                    .clip(CircleShape).background(sportRed),
            )
        }
    }
}
