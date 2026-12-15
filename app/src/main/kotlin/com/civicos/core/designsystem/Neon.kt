package com.civicos.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Marco de neón del diseño HUD: fondo negro con un toque rojo, borde rojo y
 * un resplandor hecho con varios trazos de opacidad decreciente (sin blur,
 * para no cargar la GPU del estéreo). Sólo se redibuja si cambia el tamaño.
 */
fun Modifier.neonFrame(
    color: Color,
    corner: Dp = 18.dp,
    glow: Float = 1f,
    fill: Boolean = true,
): Modifier = drawBehind {
    val r = corner.toPx()
    if (fill) {
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF140A0D), Color(0xFF060507))),
            cornerRadius = CornerRadius(r, r),
        )
        // Brillo rojo tenue que sube desde la orilla de abajo.
        drawRoundRect(
            Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = 0.10f * glow)), startY = size.height * 0.55f, endY = size.height),
            cornerRadius = CornerRadius(r, r),
        )
    }
    if (glow > 0f) {
        for (i in 3 downTo 1) {
            val spread = i * 2.2f.dp.toPx()
            drawRoundRect(
                color.copy(alpha = 0.07f * glow),
                topLeft = Offset(-spread / 2, -spread / 2),
                size = Size(size.width + spread, size.height + spread),
                cornerRadius = CornerRadius(r + spread / 2, r + spread / 2),
                style = Stroke(width = spread),
            )
        }
    }
    drawRoundRect(
        Brush.verticalGradient(listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.45f), color.copy(alpha = 0.9f))),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.6f.dp.toPx()),
    )
}

/** Fondo general: negro con un halo rojo oscuro abajo y una retícula hexagonal muy tenue. */
@Composable
fun HudBackground(modifier: Modifier = Modifier) {
    val red = CivicTheme.colors.primary
    Canvas(modifier.fillMaxSize()) {
        drawRect(Color(0xFF020203))
        drawRect(
            Brush.radialGradient(listOf(red.copy(alpha = 0.13f), Color.Transparent), center = Offset(size.width / 2, size.height * 0.55f), radius = size.width * 0.55f),
        )
        // Retícula hexagonal (sólo líneas cortas, muy tenue).
        val hex = 26.dp.toPx()
        val h = hex * 0.866f
        val line = Color.White.copy(alpha = 0.025f)
        var row = 0
        var y = 0f
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else hex * 1.5f
            while (x < size.width) {
                drawLine(line, Offset(x, y), Offset(x + hex, y), strokeWidth = 1f)
                drawLine(line, Offset(x + hex, y), Offset(x + hex * 1.5f, y + h), strokeWidth = 1f)
                drawLine(line, Offset(x, y), Offset(x - hex * 0.5f, y + h), strokeWidth = 1f)
                x += hex * 3f
            }
            y += h
            row++
        }
    }
}
