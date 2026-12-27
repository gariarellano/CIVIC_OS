package com.civicos.core.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Fondo de la cabina: luz detrás del auto, malla de hexágonos, haces laterales y un piso en
 * perspectiva que se pierde en el horizonte.
 *
 * Se dibuja una sola vez en una imagen del tamaño de la pantalla; después cada cuadro sólo la
 * copia, así que cuesta lo mismo que un color plano aunque el tablero se esté moviendo.
 *
 * @param vivid true en Inicio. En las demás pantallas la luz baja para que el texto mande.
 */
@Composable
fun CockpitBackground(vivid: Boolean, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    Spacer(
        modifier.drawWithCache {
            val image = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
            CanvasDrawScope().draw(this, layoutDirection, Canvas(image), size) { drawCockpit(colors, if (vivid) 1f else 0.5f) }
            onDrawBehind { drawImage(image) }
        },
    )
}

private fun DrawScope.drawCockpit(colors: CivicColors, strength: Float) {
    val w = size.width
    val h = size.height
    val light = colors.glow
    // De día la misma escena, mucho más tenue; en Sport el fondo ya es rojo y necesita menos luz.
    val k = strength * when {
        !colors.isDark -> 0.45f
        colors.isSport -> 0.7f
        else -> 1f
    }
    val center = Offset(w * GLOW_X, h * GLOW_Y)
    val horizon = h * HORIZON

    drawRect(
        Brush.verticalGradient(
            0f to colors.surface, HORIZON to lerp(colors.background, light, 0.10f * k), 1f to colors.surface,
        ),
    )
    // Luz ancha detrás del auto.
    scale(scaleX = 1.7f, scaleY = 1f, pivot = center) {
        drawCircle(
            Brush.radialGradient(
                0f to light.copy(alpha = 0.42f * k), 0.45f to light.copy(alpha = 0.16f * k), 1f to Color.Transparent,
                center = center, radius = h * 0.62f,
            ),
            radius = h * 0.62f, center = center,
        )
    }

    drawHexMesh(light, center, horizon, k)
    drawBeams(light, k)
    drawFloor(light, horizon, center.x, k)

    // Orillas oscuras: dan profundidad y separan el menú y la barra.
    if (colors.isDark) {
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.8f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.5f),
            ),
        )
    }
}

/** Malla de hexágonos que se enciende cerca de la luz; algunas celdas van rellenas. */
private fun DrawScope.drawHexMesh(light: Color, center: Offset, horizon: Float, k: Float) {
    val r = 27.dp.toPx()
    val stepX = r * 1.5f
    val stepY = r * 3f.pow(0.5f)
    val cell = Path()
    var column = 0
    var x = 0f
    while (x < size.width + r) {
        var y = if (column % 2 == 0) 0f else stepY / 2
        var row = 0
        while (y < horizon + r) {
            val far = hypot((x - center.x) / (size.width * 0.62f), (y - center.y) / (size.height * 0.75f))
            val floorFade = ((horizon + r - y) / (size.height * 0.16f)).coerceIn(0f, 1f)
            val shine = (1f - far).coerceIn(0.10f, 1f) * floorFade * k
            cell.reset()
            for (i in 0..5) {
                val a = PI.toFloat() / 3f * i
                val px = x + r * 0.94f * cos(a)
                val py = y + r * 0.94f * sin(a)
                if (i == 0) cell.moveTo(px, py) else cell.lineTo(px, py)
            }
            cell.close()
            // Patrón fijo, sin azar: siempre se ve igual.
            if ((column * 7 + row * 13) % 11 == 0) drawPath(cell, light.copy(alpha = 0.11f * shine))
            drawPath(cell, light.copy(alpha = 0.24f * shine), style = Stroke(1.dp.toPx()))
            y += stepY
            row++
        }
        x += stepX
        column++
    }
}

/** Haces que bajan de las esquinas hacia el centro. */
private fun DrawScope.drawBeams(light: Color, k: Float) {
    val w = size.width
    val h = size.height
    for (side in listOf(0f, 1f)) {
        fun x(v: Float) = if (side == 0f) v * w else (1f - v) * w
        for ((from, to, width) in BEAMS) {
            val start = Offset(x(from), 0f)
            val end = Offset(x(to), h * HORIZON)
            fun fade(alpha: Float) = Brush.linearGradient(
                0f to Color.Transparent, 0.35f to light.copy(alpha = alpha * k), 1f to Color.Transparent, start = start, end = end,
            )
            drawLine(fade(0.10f), start, end, strokeWidth = width.dp.toPx() * 5)
            drawLine(fade(0.55f), start, end, strokeWidth = width.dp.toPx())
        }
    }
}

/** Piso en perspectiva: líneas que salen del horizonte y travesaños cada vez más separados. */
private fun DrawScope.drawFloor(light: Color, horizon: Float, vanishX: Float, k: Float) {
    val w = size.width
    val depth = size.height - horizon
    val down = Brush.verticalGradient(
        0f to Color.Transparent, 0.25f to light.copy(alpha = 0.34f * k), 1f to light.copy(alpha = 0.10f * k), startY = horizon, endY = size.height,
    )
    for (i in -14..14) {
        drawLine(down, Offset(vanishX + i * w * 0.028f, horizon), Offset(vanishX + i * w * 0.16f, size.height), strokeWidth = 1.2.dp.toPx())
    }
    for (i in 1..9) {
        val y = horizon + depth * (i / 9f).pow(2.1f)
        val across = Brush.horizontalGradient(
            0f to Color.Transparent, GLOW_X to light.copy(alpha = 0.36f * k * (1f - abs(i - 4) / 9f)), 1f to Color.Transparent,
        )
        drawLine(across, Offset(0f, y), Offset(w, y), strokeWidth = 1.2.dp.toPx())
    }
    // Línea del horizonte, lo más brillante del fondo.
    fun line(alpha: Float) = Brush.horizontalGradient(0f to Color.Transparent, GLOW_X to light.copy(alpha = alpha * k), 0.9f to Color.Transparent)
    drawLine(line(0.10f), Offset(0f, horizon), Offset(w, horizon), strokeWidth = 16.dp.toPx())
    drawLine(line(0.22f), Offset(0f, horizon), Offset(w, horizon), strokeWidth = 5.dp.toPx())
    drawLine(line(0.75f), Offset(0f, horizon), Offset(w, horizon), strokeWidth = 1.4.dp.toPx())
}

/** Centro del tablero de Inicio, detrás del auto. */
private const val GLOW_X = 0.43f
private const val GLOW_Y = 0.42f
private const val HORIZON = 0.56f
private val BEAMS = listOf(Triple(0.10f, 0.30f, 2.5f), Triple(0.15f, 0.33f, 1.2f), Triple(0.02f, 0.20f, 1.2f))

/**
 * Panel de cristal: deja pasar un poco del fondo, tiene la luz arriba y una orilla que se
 * apaga hacia abajo. [neon] enciende la orilla (paneles de Inicio).
 */
fun Modifier.glassPanel(colors: CivicColors, shape: Shape = CardShape, neon: Boolean = false): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            0f to colors.cardElevated.copy(alpha = 0.94f), 0.35f to colors.card.copy(alpha = 0.90f), 1f to lerp(colors.card, colors.surface, 0.55f).copy(alpha = 0.92f),
        ),
    )
    .border(
        if (neon) 1.6.dp else 1.dp,
        if (neon) {
            Brush.verticalGradient(listOf(colors.glow.copy(alpha = 0.95f), colors.glow.copy(alpha = 0.35f), colors.glow.copy(alpha = 0.65f)))
        } else {
            Brush.verticalGradient(listOf(colors.outline, colors.outline.copy(alpha = 0.35f)))
        },
        shape,
    )

/** Barra superior con la placa central del logotipo y el filo de luz que la rodea. */
fun Modifier.topPlate(colors: CivicColors): Modifier = drawWithCache {
    val w = size.width
    val bottom = size.height - 2.dp.toPx()
    val cx = w / 2
    val wide = 232.dp.toPx()
    val narrow = 196.dp.toPx()
    val plate = Path().apply {
        moveTo(cx - wide, 0f)
        lineTo(cx - narrow, bottom)
        lineTo(cx + narrow, bottom)
        lineTo(cx + wide, 0f)
        close()
    }
    val edge = Path().apply {
        moveTo(cx - wide, 0f)
        lineTo(cx - narrow, bottom)
        lineTo(cx + narrow, bottom)
        lineTo(cx + wide, 0f)
    }
    val fill = Brush.verticalGradient(listOf(colors.cardElevated, lerp(colors.card, colors.glow, 0.16f)))
    val bar = Brush.verticalGradient(listOf(colors.surface.copy(alpha = 0.95f), colors.surface.copy(alpha = 0.55f)))
    val left = Brush.horizontalGradient(listOf(Color.Transparent, colors.glow), startX = 0f, endX = cx - narrow)
    val right = Brush.horizontalGradient(listOf(colors.glow, Color.Transparent), startX = cx + narrow, endX = w)
    onDrawBehind {
        drawRect(bar, size = Size(w, bottom))
        drawLine(left, Offset(0f, bottom), Offset(cx - narrow, bottom), strokeWidth = 1.5.dp.toPx())
        drawLine(right, Offset(cx + narrow, bottom), Offset(w, bottom), strokeWidth = 1.5.dp.toPx())
        drawPath(plate, fill)
        drawPath(edge, colors.glow.copy(alpha = 0.22f), style = Stroke(9.dp.toPx()))
        drawPath(edge, colors.glow, style = Stroke(2.2.dp.toPx()))
    }
}
