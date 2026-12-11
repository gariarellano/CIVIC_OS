package com.civicos.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Indicador circular animado (velocímetro / tacómetro).
 * Si [value] es nulo se muestra "N/D" y el arco queda vacío.
 */
@Composable
fun ArcGauge(
    value: Float?,
    maxValue: Float,
    valueText: String,
    unit: String,
    label: String,
    modifier: Modifier = Modifier,
    color: Color = CivicTheme.colors.primary,
    dangerFrom: Float? = null,
    tickCount: Int = 9,
    /** Barrido de la aguja hasta el máximo y de regreso (presentación al abrir la app). */
    startupSweep: Boolean = false,
) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val target = ((value ?: 0f) / maxValue).coerceIn(0f, 1f)
    // Interpolación suave de la aguja entre lecturas (el OBD2 llega en saltos).
    val smooth by animateFloatAsState(
        targetValue = target,
        animationSpec = if (animate) spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow) else snap(),
        label = "gauge",
    )
    val sweep = remember { Animatable(0f) }
    var sweeping by remember { mutableStateOf(startupSweep && animate) }
    val latestTarget by rememberUpdatedState(target)
    LaunchedEffect(Unit) {
        if (sweeping) {
            delay(350)
            sweep.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
            // Regresa hasta la lectura actual para que no haya salto al terminar.
            sweep.animateTo(latestTarget, tween(550, easing = FastOutSlowInEasing))
            sweeping = false
        }
    }
    val inRedline = value != null && dangerFrom != null && value >= dangerFrom
    val redPulse = if (inRedline) rememberBlink(true, periodMs = 380) else 1f
    Box(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val fraction = if (sweeping) sweep.value else smooth
            val strokeWidth = size.minDimension * 0.07f
            val inset = strokeWidth / 2 + size.minDimension * 0.04f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val start = 150f
            val sweepAngle = 240f
            drawArc(
                color = colors.outline.copy(alpha = 0.6f), startAngle = start, sweepAngle = sweepAngle, useCenter = false,
                topLeft = topLeft, size = arcSize, style = Stroke(strokeWidth, cap = StrokeCap.Round),
            )
            if (dangerFrom != null) {
                val dangerStart = start + sweepAngle * (dangerFrom / maxValue)
                // En zona roja la franja pulsa (parpadeo rápido) para llamar la atención.
                val dangerAlpha = if (inRedline) 0.35f + 0.6f * redPulse else 0.35f
                drawArc(
                    color = colors.danger.copy(alpha = dangerAlpha), startAngle = dangerStart,
                    sweepAngle = start + sweepAngle - dangerStart, useCenter = false,
                    topLeft = topLeft, size = arcSize, style = Stroke(strokeWidth, cap = StrokeCap.Butt),
                )
            }
            if ((value != null || sweeping) && fraction > 0.001f) {
                val active = if (inRedline) colors.danger else color
                drawArc(
                    brush = Brush.sweepGradient(listOf(active.copy(alpha = 0.5f), active, active.copy(alpha = 0.5f))),
                    startAngle = start, sweepAngle = sweepAngle * fraction, useCenter = false,
                    topLeft = topLeft, size = arcSize, style = Stroke(strokeWidth, cap = StrokeCap.Round),
                )
                // Punta de la aguja: un punto brillante al final del arco.
                val tipAngle = Math.toRadians((start + sweepAngle * fraction).toDouble())
                val arcRadius = arcSize.width / 2
                val c = Offset(size.width / 2, size.height / 2)
                val tip = Offset(c.x + (arcRadius * cos(tipAngle)).toFloat(), c.y + (arcRadius * sin(tipAngle)).toFloat())
                drawCircle(Color.White.copy(alpha = 0.25f), radius = strokeWidth * 0.95f, center = tip)
                drawCircle(Color.White, radius = strokeWidth * 0.42f, center = tip)
            }
            // Marcas
            val radius = min(size.width, size.height) / 2 - inset - strokeWidth * 1.2f
            val center = Offset(size.width / 2, size.height / 2)
            for (i in 0 until tickCount) {
                val angle = Math.toRadians((start + sweepAngle * i / (tickCount - 1)).toDouble())
                val outer = Offset(center.x + (radius * cos(angle)).toFloat(), center.y + (radius * sin(angle)).toFloat())
                val inner = Offset(center.x + ((radius - strokeWidth * 0.6f) * cos(angle)).toFloat(), center.y + ((radius - strokeWidth * 0.6f) * sin(angle)).toFloat())
                drawLine(colors.secondaryText.copy(alpha = 0.5f), inner, outer, strokeWidth = 2f)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(valueText, style = MaterialTheme.typography.displayMedium, color = colors.text, fontWeight = FontWeight.Light)
            Text(unit, style = MaterialTheme.typography.labelMedium, color = colors.secondaryText)
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = colors.secondaryText.copy(alpha = 0.7f))
        }
    }
}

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
