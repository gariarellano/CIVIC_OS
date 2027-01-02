package com.civicos.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.civicos.R

/**
 * Fondo de la cabina: hexágonos encendidos, haces de luz y un piso que los refleja. Es la imagen
 * cabina_fondo (1280 × 720), con los hexágonos centrados en el tablero de Inicio.
 *
 * Se compone una sola vez en una imagen del tamaño de la pantalla; después cada cuadro sólo la
 * copia, así que cuesta lo mismo que un color plano aunque el tablero se esté moviendo.
 *
 * @param vivid true en Inicio. En las demás pantallas la luz baja para que el texto mande.
 */
@Composable
fun CockpitBackground(vivid: Boolean, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    val scene = ImageBitmap.imageResource(R.drawable.cabina_fondo)
    Spacer(
        modifier.drawWithCache {
            val image = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
            CanvasDrawScope().draw(this, layoutDirection, Canvas(image), size) { drawCockpit(scene, colors, if (vivid) 1f else 0.5f) }
            onDrawBehind { drawImage(image) }
        },
    )
}

private fun DrawScope.drawCockpit(scene: ImageBitmap, colors: CivicColors, strength: Float) {
    // De día la misma escena, mucho más tenue; en Sport el fondo ya es rojo y necesita menos luz.
    val k = strength * when {
        !colors.isDark -> 0.45f
        colors.isSport -> 0.7f
        else -> 0.9f
    }
    drawRect(colors.background)
    drawImage(
        scene,
        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        alpha = k,
        // De noche la imagen suma su luz al fondo. De día sumar luz no se ve: se tiñe del color de la luz.
        colorFilter = if (colors.isDark) null else lightOnly(colors.glow),
        blendMode = if (colors.isDark) BlendMode.Screen else BlendMode.SrcOver,
        filterQuality = FilterQuality.Medium,
    )

    // Orillas oscuras: dan profundidad y separan el menú y la barra.
    if (colors.isDark) {
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.8f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.5f),
            ),
        )
    }
}

/** Pinta todo de [light] y usa el rojo de la imagen como opacidad: lo negro queda transparente. */
private fun lightOnly(light: Color) = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0f, 0f, 0f, 0f, light.red * 255f,
            0f, 0f, 0f, 0f, light.green * 255f,
            0f, 0f, 0f, 0f, light.blue * 255f,
            1f, 0f, 0f, 0f, 0f,
        ),
    ),
)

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
