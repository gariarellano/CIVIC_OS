package com.civicos.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.designsystem.CivicTheme

/** Atajo a una pantalla interna de Civic OS dentro del cajón de apps. */
data class InternalTile(val label: String, val icon: ImageVector, val onClick: () -> Unit, val pending: Boolean = false)

/** Cajón con todas las aplicaciones instaladas (función de launcher). */
@Composable
fun AppsScreen(
    viewModel: LauncherViewModel,
    onOpenDiagnostics: () -> Unit,
    onOpenObd: () -> Unit,
    onOpenDeveloper: () -> Unit,
    onOpenAssistant: () -> Unit,
) {
    val colors = CivicTheme.colors
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshApps() }
    val internal = listOf(
        InternalTile("Diagnóstico", Icons.Outlined.HealthAndSafety, onOpenDiagnostics),
        InternalTile("Conexión OBD2", Icons.Outlined.Bluetooth, onOpenObd),
        InternalTile("Simulador", Icons.Outlined.DeveloperMode, onOpenDeveloper),
        InternalTile("CIVIC AI", Icons.Outlined.SmartToy, onOpenAssistant, pending = true),
    )
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Civic OS", color = colors.secondaryText, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        }
        items(internal, key = { "internal-" + it.label }) { tile ->
            Tile(label = tile.label + if (tile.pending) " (pendiente)" else "", onClick = tile.onClick) {
                Box(Modifier.size(80.dp).clip(RoundedCornerShape(20.dp)).background(colors.primary.copy(alpha = if (tile.pending) 0.08f else 0.18f)), contentAlignment = Alignment.Center) {
                    Icon(tile.icon, null, tint = if (tile.pending) colors.secondaryText else colors.primary, modifier = Modifier.size(46.dp))
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Aplicaciones instaladas (${apps.size})", color = colors.secondaryText, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
        }
        items(apps, key = { it.key }) { app ->
            Tile(label = app.label, onClick = { viewModel.launch(app) }) {
                val icon = app.icon
                if (icon != null) {
                    Image(icon, contentDescription = app.label, modifier = Modifier.size(80.dp))
                } else {
                    Box(Modifier.size(80.dp).clip(RoundedCornerShape(20.dp)).background(colors.cardElevated))
                }
            }
        }
    }
}

@Composable
private fun Tile(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val colors = CivicTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Spacer(Modifier.height(10.dp))
        Text(label, color = colors.text, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}
