package com.civicos.feature.shell

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme
import com.civicos.launcher.DockShortcut
import com.civicos.launcher.InstalledApp

/**
 * Dock inferior de accesos rápidos. Toque: abrir. Mantener presionado:
 * elegir otra app para ese acceso.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Dock(
    iconFor: (DockShortcut) -> InstalledApp?,
    onOpen: (DockShortcut) -> Unit,
    onLongPress: (DockShortcut) -> Unit,
) {
    val colors = CivicTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF17181D), Color(0xFF0B0C0F))))
            .border(1.dp, Brush.horizontalGradient(listOf(colors.primary, colors.outline, colors.outline, colors.primary)), RoundedCornerShape(26.dp)),
    ) {
        Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            DockShortcut.entries.forEach { shortcut ->
                val app = iconFor(shortcut)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .combinedClickable(onClick = { onOpen(shortcut) }, onLongClick = { onLongPress(shortcut) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(if (app?.icon != null) Color.Transparent else colors.cardElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bitmap = app?.icon
                        if (bitmap != null) {
                            Image(bitmap, contentDescription = shortcut.label, modifier = Modifier.size(64.dp))
                        } else {
                            Icon(
                                shortcut.fallbackIcon, contentDescription = shortcut.label,
                                tint = if (shortcut.internal) colors.warning else colors.text, modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(shortcut.label, color = colors.text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
