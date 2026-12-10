package com.civicos.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme

/** Menú lateral con botones grandes (≥ 76 unidades de alto). */
@Composable
fun NavRail(selected: RailDestination, onSelect: (RailDestination) -> Unit, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    Column(
        modifier.width(214.dp).fillMaxHeight().padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RailDestination.entries.forEach { d ->
            val isSelected = d == selected
            val shape = RoundedCornerShape(16.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(shape)
                    .background(
                        if (isSelected) Brush.horizontalGradient(listOf(colors.primary.copy(alpha = 0.55f), colors.primary.copy(alpha = 0.12f)))
                        else Brush.horizontalGradient(listOf(colors.card, colors.card)),
                    )
                    .clickable { onSelect(d) },
            ) {
                if (isSelected) {
                    Box(Modifier.align(Alignment.CenterStart).width(5.dp).fillMaxHeight(0.6f).clip(RoundedCornerShape(50)).background(colors.primary))
                }
                Row(Modifier.align(Alignment.CenterStart).padding(start = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(d.icon, contentDescription = d.label, tint = if (isSelected) Color.White else colors.text.copy(alpha = 0.85f), modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(
                        d.label,
                        color = if (isSelected) Color.White else colors.text.copy(alpha = 0.85f),
                        fontSize = 22.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
