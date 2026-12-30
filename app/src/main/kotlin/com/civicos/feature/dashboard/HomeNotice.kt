package com.civicos.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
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
import com.civicos.core.designsystem.rememberBlink
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.MaintenanceLevel
import com.civicos.core.model.VehicleWarning
import com.civicos.feature.shell.HealthTab
import com.civicos.feature.shell.Routes
import com.civicos.feature.shell.VehicleUiState

/** Lo más urgente que hay que decir en Inicio y a dónde lleva. */
data class HomeNotice(val text: String, val tint: Color, val route: String, val critical: Boolean)

/** Aviso en la placa central de la barra, en lugar del logotipo. Los críticos laten. */
@Composable
fun NoticePlate(notice: HomeNotice, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val ink = contentOn(notice.tint)
    val blink = rememberBlink(notice.critical)
    Row(
        modifier.graphicsLayer { alpha = blink }.height(50.dp).clip(RoundedCornerShape(12.dp)).background(notice.tint)
            .clickable { onOpen(notice.route) }.padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            notice.text, color = ink, fontSize = 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Icon(Icons.Outlined.ChevronRight, null, tint = ink, modifier = Modifier.size(26.dp))
    }
}

/** Lo más urgente que hay que decir, o cómo empezar si el auto todavía no está conectado. */
@Composable
@ReadOnlyComposable
fun homeNotice(state: VehicleUiState, newVersion: String?): HomeNotice? {
    val colors = CivicTheme.colors
    val warning = state.warnings.firstOrNull { it in CRITICAL } ?: state.warnings.firstOrNull()
    val service = state.nextService?.takeIf { it.level == MaintenanceLevel.DUE || it.level == MaintenanceLevel.SOON }
    return when {
        warning != null -> HomeNotice(
            warning.label + if (state.snapshot.source.isSimulated) " (simulado)" else "",
            if (warning in CRITICAL) colors.danger else colors.warning, Routes.health(), critical = warning in CRITICAL,
        )
        state.snapshot.source == DataSourceType.NONE && state.connection is ConnectionState.Disconnected ->
            HomeNotice("Conecta tu escáner para ver el auto", colors.primary, Routes.OBD, critical = false)
        service != null -> HomeNotice(
            service.reminderText(), if (service.level == MaintenanceLevel.DUE) colors.danger else colors.warning,
            Routes.health(HealthTab.MAINTENANCE), critical = false,
        )
        // Lo último en importancia y sólo con el auto parado: se instala así.
        newVersion != null && (state.snapshot.speedKmh ?: 0.0) < 1.0 ->
            HomeNotice("Hay una versión nueva: $newVersion", colors.primary, Routes.SETTINGS, critical = false)
        else -> null
    }
}

private val CRITICAL = setOf(VehicleWarning.OVERHEATING, VehicleWarning.LOW_BATTERY)
