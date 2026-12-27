package com.civicos.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Arco de segmentos que cruza toda la pantalla, como el tacómetro del S2000: cada
 * segmento es más largo que el anterior, así la fuerza se ve antes de leer el número.
 * Sólo dibuja en Canvas; la animación no recompone la pantalla.
 *
 * @param fraction lectura de 0 a 1, o null si no hay dato (arco apagado).
 * @param zero fracción donde empieza a llenarse (el 0 psi del turbo no está en la orilla).
 * @param hotFrom fracción donde empieza la zona alta.
 * @param marks rótulos junto al arco: posición de 0 a 1 y texto.
 */
@Composable
fun SweepArch(
    fraction: Float?,
    marks: List<Pair<Float, String>>,
    modifier: Modifier = Modifier,
    zero: Float = 0f,
    hotFrom: Float = 1f,
    color: Color = CivicTheme.colors.primary,
    hotColor: Color = CivicTheme.colors.danger,
    segments: Int = 72,
    /** Largo de los segmentos; 1 es el del tablero. */
    thickness: Float = 1f,
    /** Barrido completo de presentación al abrir la app. */
    startupSweep: Boolean = false,
) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val target = (fraction ?: zero).coerceIn(0f, 1f)
    val smooth = animateFloatAsState(
        targetValue = target,
        animationSpec = if (animate) spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow) else snap(),
        label = "arch",
    )
    val sweep = remember { Animatable(zero) }
    var sweeping by remember { mutableStateOf(startupSweep && animate) }
    val latestTarget by rememberUpdatedState(target)
    LaunchedEffect(Unit) {
        if (sweeping) {
            delay(300)
            sweep.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            sweep.animateTo(latestTarget, tween(600, easing = FastOutSlowInEasing))
            sweeping = false
        }
    }
    val hot = fraction != null && hotFrom < 1f && fraction >= hotFrom
    val pulse = if (hot) rememberBlink(true, periodMs = 180) else 1f
    val measurer = rememberTextMeasurer()
    val markStyle = figureStyle(24.sp)
    val layouts = remember(marks, markStyle) { marks.map { (at, text) -> at to measurer.measure(text, markStyle) } }
    Canvas(modifier) {
        val reading = if (sweeping) sweep.value else smooth.value
        val lit = fraction != null || sweeping
        val rx = size.width / 2 - 6.dp.toPx()
        val ry = size.height - 10.dp.toPx()
        val cx = size.width / 2
        val cy = size.height
        // De izquierda a derecha pasando por arriba, sin llegar a la horizontal.
        fun direction(at: Float): Offset {
            val angle = Math.toRadians((ARCH_START + (ARCH_END - ARCH_START) * at).toDouble())
            return Offset(cos(angle).toFloat(), sin(angle).toFloat())
        }
        val width = (size.width * 1.35f / segments) * 0.62f
        // Filo de luz por fuera del arco, más intenso hasta donde llega la lectura.
        fun rim(from: Float, to: Float): Path = Path().apply {
            for (i in 0..RIM_STEPS) {
                val d = direction(from + (to - from) * i / RIM_STEPS)
                val x = cx + (rx + 5.dp.toPx()) * d.x
                val y = cy + (ry + 5.dp.toPx()) * d.y
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(rim(0f, 1f), colors.outline.copy(alpha = 0.7f), style = Stroke(1.5.dp.toPx()))
        if (lit && reading != zero) {
            val litRim = rim(zero, reading)
            drawPath(litRim, color.copy(alpha = 0.22f), style = Stroke(8.dp.toPx()))
            drawPath(litRim, color, style = Stroke(2.dp.toPx()))
        }
        for (i in 0 until segments) {
            val at = (i + 0.5f) / segments
            val d = direction(at)
            val length = ((16f + 40f * at) * thickness).dp.toPx()
            val outer = Offset(cx + rx * d.x, cy + ry * d.y)
            val inner = Offset(cx + (rx - length) * d.x, cy + (ry - length) * d.y)
            val on = lit && if (reading >= zero) at in zero..reading else at in reading..zero
            val isHot = at >= hotFrom
            val c = when {
                on && isHot -> hotColor.copy(alpha = pulse)
                // La luz crece hacia la punta: se ve hacia dónde va la aguja.
                on -> color.copy(alpha = 0.5f + 0.5f * (1f - kotlin.math.abs(reading - at) / 0.45f).coerceIn(0f, 1f))
                isHot -> hotColor.copy(alpha = 0.32f)
                else -> colors.outline.copy(alpha = 0.55f)
            }
            // Resplandor de los últimos segmentos encendidos.
            val fromTip = kotlin.math.abs(reading - at)
            if (on && fromTip < GLOW_SPAN) {
                val glow = 1f - fromTip / GLOW_SPAN
                drawLine(c.copy(alpha = 0.16f * glow), inner, outer, strokeWidth = width * 3.4f)
                drawLine(c.copy(alpha = 0.26f * glow), inner, outer, strokeWidth = width * 2f)
            }
            drawLine(c, inner, outer, strokeWidth = width)
        }
        layouts.forEach { (at, layout) ->
            val d = direction(at)
            val gap = ((16f + 40f * at) * thickness + 24f).dp.toPx()
            val c = Offset(cx + (rx - gap) * d.x, cy + (ry - gap) * d.y)
            drawText(
                layout, color = if (at >= hotFrom) hotColor else colors.secondaryText,
                topLeft = Offset(c.x - layout.size.width / 2, c.y - layout.size.height / 2),
            )
        }
    }
}

private const val GLOW_SPAN = 0.09f
private const val RIM_STEPS = 48
private const val ARCH_START = 188f
private const val ARCH_END = 352f

/** Gráfica de línea sencilla y ligera (sin dependencias externas). */
@Composable
fun LineChart(
    values: List<Float>,
    modifier: Modifier = Modifier,
    color: Color = CivicTheme.colors.primary,
    minValue: Float? = null,
    maxValue: Float? = null,
    thresholds: List<Pair<Float, Color>> = emptyList(),
) {
    val colors = CivicTheme.colors
    // Muchas muestras (24 h cada 15 s) se promedian en grupos para que la línea se lea.
    val points = remember(values) { downsample(values, MAX_CHART_POINTS) }
    Canvas(modifier) {
        val values = points
        val gridColor = colors.outline.copy(alpha = 0.5f)
        for (i in 0..3) {
            val y = size.height * i / 3f
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        if (values.size < 2) return@Canvas
        val lo = minValue ?: values.min()
        val hi = (maxValue ?: values.max()).let { if (it - lo < 0.001f) lo + 1f else it }
        fun yOf(v: Float) = size.height - (v - lo) / (hi - lo) * size.height
        thresholds.forEach { (v, c) ->
            if (v in lo..hi) drawLine(c.copy(alpha = 0.6f), Offset(0f, yOf(v)), Offset(size.width, yOf(v)), strokeWidth = 2f)
        }
        val stepX = size.width / (values.size - 1)
        val path = androidx.compose.ui.graphics.Path()
        values.forEachIndexed { i, v ->
            val p = Offset(i * stepX, yOf(v.coerceIn(lo, hi)))
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        // Relleno suave bajo la línea
        val fill = androidx.compose.ui.graphics.Path().apply {
            addPath(path)
            lineTo((values.size - 1) * stepX, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(fill, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), Color.Transparent)))
        drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

private const val MAX_CHART_POINTS = 180

private fun downsample(values: List<Float>, max: Int): List<Float> {
    if (values.size <= max) return values
    val bucket = values.size.toFloat() / max
    return List(max) { i ->
        val from = (i * bucket).toInt()
        val to = ((i + 1) * bucket).toInt().coerceAtMost(values.size).coerceAtLeast(from + 1)
        values.subList(from, to).average().toFloat()
    }
}
