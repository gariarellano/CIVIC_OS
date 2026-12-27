package com.civicos.feature.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.DarkCivicColors
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.figureStyle
import com.civicos.core.designsystem.glassPanel
import com.civicos.core.designsystem.rememberBlink
import com.civicos.core.model.WarningEvaluator
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * El tanque del auto: el panel completo se llena hasta el nivel real y la superficie se
 * mueve. En reserva el líquido es rojo y late. Los litros son una estimación con el
 * tamaño de tanque de Ajustes. Todo se dibuja en un Canvas a ~30 fps.
 */
@Composable
fun FuelTank(
    levelPercent: Double?,
    tankLiters: Double,
    rangeText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** El líquido sube desde el fondo; los números muestran el dato real desde el principio. */
    fillUp: Boolean = false,
) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val low = levelPercent != null && levelPercent <= WarningEvaluator.LOW_FUEL_PERCENT
    val warn = levelPercent != null && levelPercent <= WarningEvaluator.LOW_FUEL_PERCENT * 2
    val level = ((levelPercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
    val liters = levelPercent?.let { it / 100.0 * tankLiters }
    val missing = liters?.let { (tankLiters - it).coerceAtLeast(0.0) }
    val pulse = rememberBlink(low, periodMs = 900)
    // Se oscurece hacia el fondo: da volumen y el texto blanco se lee dentro y fuera del líquido.
    val liquid = when {
        low -> Color(0xFFD7332B)
        warn -> Color(0xFFB36A00)
        else -> Color(0xFF12855A)
    }
    // De día el tanque sigue oscuro: así el texto blanco contrasta dentro y fuera del líquido.
    val onTank = Color.White
    val empty = if (colors.isDark) colors else DarkCivicColors

    val rise = remember { Animatable(if (fillUp && animate) 0f else 1f) }
    LaunchedEffect(levelPercent != null) {
        if (levelPercent != null) rise.animateTo(1f, tween(1_500, easing = FastOutSlowInEasing))
    }

    var phase by remember { mutableFloatStateOf(0f) }
    if (animate && levelPercent != null) {
        LaunchedEffect(Unit) {
            var last = withFrameMillis { it }
            while (true) {
                delay(33)
                val now = withFrameMillis { it }
                phase = (phase + (now - last) / 1000f) % 1000f
                last = now
            }
        }
    }

    Box(modifier.glassPanel(empty, neon = true).clickable(onClick = onClick)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (level > 0f) {
                val surface = h * (1f - level * rise.value)
                val amplitude = if (animate) 7.dp.toPx() else 0f
                fun wave(speed: Float, length: Float, shift: Float): Path = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..24) {
                        val x = w * i / 24
                        val y = surface + amplitude * sin((x / (w * length) + phase * speed) * 2f * PI.toFloat() + shift)
                        lineTo(x, y.coerceIn(0f, h))
                    }
                    lineTo(w, h)
                    close()
                }
                val body = Brush.verticalGradient(
                    listOf(liquid, lerp(liquid, Color.Black, 0.62f)), startY = surface, endY = h.coerceAtLeast(surface + 1f),
                )
                drawPath(wave(-0.3f, 1.1f, 1.3f), liquid.copy(alpha = 0.45f))
                val front = wave(0.4f, 0.85f, 0f)
                drawPath(front, body, alpha = if (low) 0.65f + 0.35f * pulse else 1f)
                // Filo brillante en la superficie; los lados y el fondo quedan fuera del panel.
                clipRect(bottom = surface + amplitude + 2.dp.toPx()) {
                    val shine = lerp(liquid, Color.White, 0.55f)
                    drawPath(front, shine.copy(alpha = 0.25f), style = Stroke(9.dp.toPx()))
                    drawPath(front, shine, style = Stroke(2.dp.toPx()))
                }
            }
            // Cuartos de tanque en la orilla derecha.
            for (quarter in 1..3) {
                val y = h * quarter / 4
                drawLine(onTank.copy(alpha = 0.5f), Offset(w - 26.dp.toPx(), y), Offset(w, y), strokeWidth = 3.dp.toPx())
            }
        }
        Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 34.dp, top = 20.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LocalGasStation, null, tint = onTank, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (low) "En reserva" else "Gasolina", color = onTank, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    levelPercent?.let { "${it.roundToInt()}" } ?: "N/D", color = onTank,
                    style = figureStyle(if (levelPercent == null) 84.sp else 148.sp), maxLines = 1,
                )
                if (levelPercent != null) {
                    Text("%", color = onTank, style = figureStyle(50.sp), modifier = Modifier.padding(start = 6.dp, bottom = 18.dp))
                }
            }
            if (rangeText != null) {
                Text("Te alcanza para", color = onTank, fontSize = 18.sp)
                Text(rangeText, color = onTank, style = figureStyle(42.sp), maxLines = 1)
            }
            if (liters != null && missing != null) {
                Spacer(Modifier.height(8.dp))
                Text("Quedan unos ${liters.roundToInt()} L", color = onTank, fontSize = 18.sp)
                Text("Le caben unos ${missing.roundToInt()} L", color = onTank, fontSize = 18.sp)
            }
        }
    }
}

