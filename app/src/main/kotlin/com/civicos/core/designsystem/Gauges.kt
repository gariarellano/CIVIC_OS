package com.civicos.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
) {
    val colors = CivicTheme.colors
    val fraction by animateFloatAsState(
        targetValue = ((value ?: 0f) / maxValue).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "gauge",
    )
    Box(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokeWidth = size.minDimension * 0.07f
            val inset = strokeWidth / 2 + size.minDimension * 0.04f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val start = 150f
            val sweep = 240f
            drawArc(
                color = colors.outline.copy(alpha = 0.6f), startAngle = start, sweepAngle = sweep, useCenter = false,
                topLeft = topLeft, size = arcSize, style = Stroke(strokeWidth, cap = StrokeCap.Round),
            )
            if (dangerFrom != null) {
                val dangerStart = start + sweep * (dangerFrom / maxValue)
                drawArc(
                    color = colors.danger.copy(alpha = 0.35f), startAngle = dangerStart,
                    sweepAngle = start + sweep - dangerStart, useCenter = false,
                    topLeft = topLeft, size = arcSize, style = Stroke(strokeWidth, cap = StrokeCap.Butt),
                )
            }
            if (value != null && fraction > 0.001f) {
                val active = if (dangerFrom != null && (value >= dangerFrom)) colors.danger else color
                drawArc(
                    brush = Brush.sweepGradient(listOf(active.copy(alpha = 0.5f), active, active.copy(alpha = 0.5f))),
                    startAngle = start, sweepAngle = sweep * fraction, useCenter = false,
                    topLeft = topLeft, size = arcSize, style = Stroke(strokeWidth, cap = StrokeCap.Round),
                )
            }
            // Marcas
            val radius = min(size.width, size.height) / 2 - inset - strokeWidth * 1.2f
            val center = Offset(size.width / 2, size.height / 2)
            for (i in 0 until tickCount) {
                val angle = Math.toRadians((start + sweep * i / (tickCount - 1)).toDouble())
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
    Canvas(modifier) {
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
        drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
}
