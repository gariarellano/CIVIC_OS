package com.civicos.feature.pending

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusDot
import com.civicos.core.designsystem.StatusPill
import com.civicos.feature.shell.PendingFeature

/** Módulo aún no implementado. Se identifica claramente como pendiente. */
@Composable
fun PendingFeatureScreen(feature: PendingFeature) {
    val colors = CivicTheme.colors
    CivicCard(Modifier.fillMaxSize(), padding = 28.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Construction, null, tint = colors.warning)
            Spacer(Modifier.width(12.dp))
            Text(feature.title, style = MaterialTheme.typography.headlineMedium, color = colors.text, modifier = Modifier.weight(1f))
            StatusPill("PENDIENTE · ${feature.phase.uppercase()}", colors.warning)
        }
        Spacer(Modifier.height(16.dp))
        Text(feature.description, style = MaterialTheme.typography.bodyLarge, color = colors.text)
        Spacer(Modifier.height(20.dp))
        SectionTitle("Requisitos antes de implementarlo")
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            feature.requirements.forEach {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(colors.secondaryText)
                    Spacer(Modifier.width(8.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Este módulo no está operativo en la versión actual. Consulte ROADMAP.md.",
            style = MaterialTheme.typography.labelMedium, color = colors.secondaryText,
        )
    }
}
