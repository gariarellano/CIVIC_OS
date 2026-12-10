package com.civicos.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * Lienzo de diseño fijo, como en las unidades de fábrica: toda la interfaz se
 * diseña para 1280 × 720 unidades y se escala a la pantalla real, sin importar
 * la densidad que reporte el estéreo (160, 213 o 240 dpi). Así los íconos y
 * textos conservan la misma proporción y tamaño visual en cualquier unidad.
 */
@Composable
fun FixedDesignCanvas(
    designWidth: Dp = 1280.dp,
    designHeight: Dp = 720.dp,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val current = LocalDensity.current
        val scale = min(maxWidth / designWidth, maxHeight / designHeight)
        val scaled = Density(density = current.density * scale, fontScale = 1f)
        CompositionLocalProvider(LocalDensity provides scaled) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}
