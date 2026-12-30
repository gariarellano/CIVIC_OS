package com.civicos.feature.dashboard

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.glassPanel
import com.civicos.launcher.DockShortcut
import com.civicos.launcher.InstalledApp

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
