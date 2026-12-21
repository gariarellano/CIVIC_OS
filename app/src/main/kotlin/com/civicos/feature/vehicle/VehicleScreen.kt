package com.civicos.feature.vehicle

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicPalette
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.OptionSelector
import com.civicos.feature.battery.BatteryScreen
import com.civicos.feature.diagnostics.DiagnosticsScreen
import com.civicos.feature.health.HealthSummaryScreen
import com.civicos.feature.maintenance.MaintenanceScreen
import com.civicos.feature.performance.PerformanceScreen
import com.civicos.feature.shell.HealthTab
import com.civicos.feature.shell.SportTab
import com.civicos.feature.shell.VehicleUiState
import com.civicos.feature.sport.SportScreen

/** Sección Sport: turbo simulado con sonido y cronómetro de 0 a 100. */
@Composable
fun SportHubScreen(state: VehicleUiState, initialTab: SportTab) {
    TabbedSection(
        tabs = SportTab.entries,
        initialTab = initialTab,
        label = { it.label },
        title = {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = CivicTheme.colors.text)) { append("SPORT ") }
                    withStyle(SpanStyle(color = CivicPalette.Primary)) { append("MODE") }
                },
                fontSize = 28.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, letterSpacing = 3.sp,
            )
        },
    ) { tab ->
        when (tab) {
            SportTab.DASHBOARD -> SportScreen(state)
            SportTab.LAUNCH -> PerformanceScreen(state)
        }
    }
}

/** Sección Salud del auto: resumen, códigos y datos en vivo, batería y mantenimiento. */
@Composable
fun HealthHubScreen(state: VehicleUiState, initialTab: HealthTab) {
    var selected by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    TabbedSection(
        tabs = HealthTab.entries,
        initialTab = selected,
        label = { it.label },
        onTabChange = { selected = it },
        title = { Text("Salud del auto", color = CivicTheme.colors.text, fontSize = 26.sp, fontWeight = FontWeight.Bold) },
    ) { tab ->
        when (tab) {
            HealthTab.SUMMARY -> HealthSummaryScreen(state, onOpenTab = { selected = it })
            HealthTab.CODES -> DiagnosticsScreen(state)
            HealthTab.BATTERY -> BatteryScreen(state)
            HealthTab.MAINTENANCE -> MaintenanceScreen(state)
        }
    }
}

/** Pestañas grandes arriba, título de la sección a la derecha y contenido con transición lateral. */
@Composable
private fun <T : Enum<T>> TabbedSection(
    tabs: List<T>,
    initialTab: T,
    label: (T) -> String,
    title: @Composable () -> Unit,
    onTabChange: ((T) -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    // Si el que llama controla la pestaña (onTabChange), se usa su valor; si no, se guarda aquí.
    var own by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val tab = if (onTabChange != null) initialTab else own
    val select: (T) -> Unit = { if (onTabChange != null) onTabChange(it) else own = it }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OptionSelector(options = tabs, selected = tab, label = label, onSelect = select)
            Spacer(Modifier.weight(1f))
            title()
        }
        Spacer(Modifier.height(12.dp))
        val animate = LocalAnimationsEnabled.current
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                if (!animate) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally(tween(260)) { it / 6 * dir } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it / 6 * dir } + fadeOut(tween(160)))
                }
            },
            label = "sectionTab",
            modifier = Modifier.fillMaxSize(),
        ) { current -> content(current) }
    }
}
