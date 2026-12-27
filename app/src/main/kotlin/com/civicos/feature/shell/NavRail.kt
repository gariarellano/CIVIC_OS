package com.civicos.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme

/** Ancho del menú lateral (ícono arriba, nombre abajo). */
val NavRailWidth = 104.dp

/** Siete secciones arriba y Ajustes al fondo. */
@Composable
fun NavRail(selected: RailDestination, onSelect: (RailDestination) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.width(NavRailWidth).fillMaxHeight().background(CivicTheme.colors.surface).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailDestination.entries.filter { it != RailDestination.SETTINGS }.forEach { d ->
            RailItem(d, d == selected, onSelect, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        RailItem(RailDestination.SETTINGS, selected == RailDestination.SETTINGS, onSelect, Modifier.height(78.dp))
    }
}

/** La sección abierta se pega al contenido: su fondo es el mismo de la pantalla. */
@Composable
private fun RailItem(d: RailDestination, isSelected: Boolean, onSelect: (RailDestination) -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val tint = if (isSelected) colors.primary else colors.secondaryText
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = 10.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
            .background(if (isSelected) colors.background else Color.Transparent)
            .clickable { onSelect(d) }
            .padding(end = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(d.icon, contentDescription = null, tint = tint, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            d.label, color = if (isSelected) colors.text else colors.secondaryText,
            fontSize = 17.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
        )
    }
}
