package com.civicos.core.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.civicos.core.model.DoorState

/**
 * Representación 2D de un sedán compacto negro (silueta genérica dibujada
 * con Canvas, inspirada en las proporciones de un Civic 2013).
 *
 * Punto de extensión: [VehicleVisualRenderer] permitirá sustituir este dibujo
 * por un modelo 3D GLB/GLTF interactivo en una fase futura.
 */
@Composable
fun CarSideView(
    modifier: Modifier = Modifier,
    doors: DoorState? = null,
    headlightsOn: Boolean = false,
    engineRunning: Boolean = false,
    backgroundColor: Color = CivicTheme.colors.card,
) {
    val colors = CivicTheme.colors
    val pulse by rememberInfiniteTransition(label = "car").animateFloat(
        initialValue = 0.35f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "pulse",
    )
    Canvas(modifier.aspectRatio(2.6f)) {
        val w = size.width
        val h = size.height
        fun p(x: Float, y: Float) = Offset(x * w, y * h)

        // Sombra en el piso
        drawOval(
            brush = Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), center = p(0.5f, 0.86f), radius = w * 0.5f),
            topLeft = p(0.02f, 0.78f), size = Size(w * 0.96f, h * 0.16f),
        )
        // Resplandor de "motor encendido"
        if (engineRunning) {
            drawOval(
                brush = Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.25f * pulse), Color.Transparent), center = p(0.5f, 0.8f), radius = w * 0.45f),
                topLeft = p(0.05f, 0.7f), size = Size(w * 0.9f, h * 0.22f),
            )
        }

        val body = Path().apply {
            moveTo(0.03f * w, 0.72f * h)
            lineTo(0.03f * w, 0.58f * h)
            quadraticTo(0.04f * w, 0.50f * h, 0.10f * w, 0.48f * h)
            lineTo(0.31f * w, 0.42f * h)
            quadraticTo(0.38f * w, 0.24f * h, 0.47f * w, 0.20f * h)
            lineTo(0.64f * w, 0.19f * h)
            quadraticTo(0.72f * w, 0.22f * h, 0.84f * w, 0.38f * h)
            lineTo(0.96f * w, 0.41f * h)
            quadraticTo(0.985f * w, 0.47f * h, 0.975f * w, 0.72f * h)
            close()
        }
        drawPath(body, Brush.verticalGradient(listOf(colors.carHighlight, colors.carBody, colors.carBody), startY = 0.18f * h, endY = 0.75f * h))
        drawPath(body, colors.carHighlight.copy(alpha = 0.9f), style = Stroke(width = 2f))

        // Ventanas
        val glass = Path().apply {
            moveTo(0.34f * w, 0.42f * h)
            quadraticTo(0.40f * w, 0.27f * h, 0.475f * w, 0.24f * h)
            lineTo(0.63f * w, 0.235f * h)
            quadraticTo(0.70f * w, 0.26f * h, 0.79f * w, 0.39f * h)
            close()
        }
        drawPath(glass, Brush.verticalGradient(listOf(Color(0xFF2A3A50), Color(0xFF0D141C)), startY = 0.22f * h, endY = 0.42f * h))
        drawLine(colors.carBody, p(0.565f, 0.235f), p(0.565f, 0.42f), strokeWidth = w * 0.012f)

        // Puertas
        drawDoor(0.33f, 0.565f, doors?.frontLeftOpen == true, colors.danger, colors.carHighlight)
        drawDoor(0.565f, 0.78f, doors?.rearLeftOpen == true, colors.danger, colors.carHighlight)
        if (doors?.trunkOpen == true) {
            drawRoundRect(colors.danger.copy(alpha = 0.45f), topLeft = p(0.86f, 0.39f), size = Size(0.11f * w, 0.08f * h), cornerRadius = CornerRadius(6f))
        }

        // Faros y calaveras
        drawRoundRect(
            if (headlightsOn) Color.White else Color(0xFF8FA3BC), topLeft = p(0.045f, 0.50f), size = Size(0.07f * w, 0.045f * h),
            cornerRadius = CornerRadius(8f),
        )
        if (headlightsOn) {
            drawOval(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, colors.primary.copy(alpha = 0.35f)), startX = 0f, endX = 0.08f * w),
                topLeft = p(-0.02f, 0.47f), size = Size(0.1f * w, 0.1f * h),
            )
        }
        drawRoundRect(Color(0xFFB3202A), topLeft = p(0.945f, 0.43f), size = Size(0.03f * w, 0.06f * h), cornerRadius = CornerRadius(6f))

        // Ruedas
        listOf(0.205f, 0.80f).forEach { cx ->
            val center = p(cx, 0.72f)
            val r = 0.085f * w
            drawCircle(backgroundColor, radius = r * 1.12f, center = center)
            drawCircle(Color(0xFF050608), radius = r, center = center)
            drawCircle(Color(0xFF4A5566), radius = r * 0.58f, center = center)
            drawCircle(Color(0xFF1A2029), radius = r * 0.22f, center = center)
            drawCircle(colors.carHighlight, radius = r * 0.58f, center = center, style = Stroke(2f))
        }
    }
}

private fun DrawScope.drawDoor(x0: Float, x1: Float, open: Boolean, danger: Color, line: Color) {
    val w = size.width
    val h = size.height
    if (open) {
        drawRect(danger.copy(alpha = 0.45f), topLeft = Offset(x0 * w, 0.43f * h), size = Size((x1 - x0) * w, 0.24f * h))
    }
    drawLine(line.copy(alpha = 0.7f), Offset(x0 * w, 0.42f * h), Offset(x0 * w, 0.68f * h), strokeWidth = 1.5f)
    drawLine(line.copy(alpha = 0.5f), Offset((x0 + 0.02f) * w, 0.50f * h), Offset((x0 + 0.06f) * w, 0.50f * h), strokeWidth = 3f)
}

/** Vista superior para la pantalla TPMS. [tireColors] en orden DI, DD, TI, TD. */
@Composable
fun CarTopView(tireColors: List<Color>, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    Canvas(modifier.aspectRatio(0.48f)) {
        val w = size.width
        val h = size.height
        val tireW = w * 0.16f
        val tireH = h * 0.15f
        val positions = listOf(
            Offset(w * 0.06f, h * 0.17f), Offset(w * 0.94f - tireW, h * 0.17f),
            Offset(w * 0.06f, h * 0.68f), Offset(w * 0.94f - tireW, h * 0.68f),
        )
        positions.forEachIndexed { i, pos ->
            val c = tireColors.getOrElse(i) { colors.secondaryText }
            drawRoundRect(c.copy(alpha = 0.25f), topLeft = pos - Offset(4f, 4f), size = Size(tireW + 8f, tireH + 8f), cornerRadius = CornerRadius(14f))
            drawRoundRect(c, topLeft = pos, size = Size(tireW, tireH), cornerRadius = CornerRadius(10f))
        }
        val bodyLeft = w * 0.16f
        val bodyWidth = w * 0.68f
        drawRoundRect(
            Brush.horizontalGradient(listOf(colors.carBody, colors.carHighlight, colors.carBody), startX = bodyLeft, endX = bodyLeft + bodyWidth),
            topLeft = Offset(bodyLeft, h * 0.04f), size = Size(bodyWidth, h * 0.92f), cornerRadius = CornerRadius(w * 0.2f),
        )
        // Parabrisas, techo y medallón
        drawRoundRect(Color(0xFF1C2838), topLeft = Offset(w * 0.24f, h * 0.27f), size = Size(w * 0.52f, h * 0.13f), cornerRadius = CornerRadius(w * 0.08f))
        drawRoundRect(colors.carBody, topLeft = Offset(w * 0.25f, h * 0.41f), size = Size(w * 0.50f, h * 0.22f), cornerRadius = CornerRadius(w * 0.05f))
        drawRoundRect(Color(0xFF1C2838), topLeft = Offset(w * 0.26f, h * 0.64f), size = Size(w * 0.48f, h * 0.09f), cornerRadius = CornerRadius(w * 0.06f))
        drawRoundRect(colors.carHighlight, topLeft = Offset(bodyLeft, h * 0.04f), size = Size(bodyWidth, h * 0.92f), cornerRadius = CornerRadius(w * 0.2f), style = Stroke(2f))
    }
}

/** Contrato para futuros renderizadores (p. ej. modelo 3D GLB/GLTF). */
interface VehicleVisualRenderer {
    val id: String
    val description: String
}
