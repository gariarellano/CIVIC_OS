package com.civicos.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicTheme

/**
 * Selector de app para un acceso del dock. Se dibuja dentro del lienzo
 * escalado (no como diálogo del sistema) para conservar el tamaño grande.
 */
@Composable
fun AppPickerOverlay(
    request: PickerRequest,
    allApps: List<InstalledApp>,
    onChoose: (InstalledApp) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CivicTheme.colors
    val suggestedKeys = request.suggested.map { it.key }.toSet()
    val ordered = request.suggested + allApps.filter { it.key !in suggestedKeys }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth(0.78f).fillMaxSize(0.86f).clip(RoundedCornerShape(24.dp)).background(colors.surface)
                .border(1.dp, colors.primary.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                .clickable(enabled = false) {}
                .padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(request.shortcut.label, color = colors.text, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    Text(request.message, color = colors.secondaryText, fontSize = 19.sp)
                }
                Spacer(Modifier.width(16.dp))
                CivicButton("Cancelar", onClick = onDismiss, outlined = true)
            }
            Spacer(Modifier.height(16.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(ordered, key = { it.key }) { app ->
                    val suggested = app.key in suggestedKeys
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(if (suggested) colors.primary.copy(alpha = 0.16f) else colors.card)
                            .clickable { onChoose(app) }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val icon = app.icon
                        if (icon != null) Image(icon, contentDescription = app.label, modifier = Modifier.size(72.dp))
                        else Box(Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)).background(colors.cardElevated))
                        Spacer(Modifier.height(8.dp))
                        Text(app.label, color = colors.text, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        if (suggested) Text("Sugerida", color = colors.primary, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
