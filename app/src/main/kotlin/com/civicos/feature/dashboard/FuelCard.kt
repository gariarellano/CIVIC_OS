package com.civicos.feature.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.rememberBlink
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.WarningEvaluator
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Indicador de gasolina tipo tanque: la tarjeta entera se llena de líquido
 * hasta el nivel real, el borde se mece, un brillo y burbujas lo recorren y
 * cambia de verde a ámbar y rojo según el nivel. En reserva el marco late en
 * rojo. Todo se dibuja en un solo Canvas a ~30 fps (sólo con animaciones).
 * Los litros son una estimación con el tanque de 50 L del Civic 2013.
 */
@Composable
fun FuelCard(levelPercent: Double?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val low = levelPercent != null && levelPercent <= WarningEvaluator.LOW_FUEL_PERCENT
    val warn = levelPercent != null && levelPercent <= WarningEvaluator.LOW_FUEL_PERCENT * 2

    // Nivel animado: se llena desde 0 la primera vez que aparece en la sesión y luego sigue al valor real.
    // El objetivo se redondea a 1 % para que las lecturas del sensor no reinicien la animación.
    val target = (((levelPercent ?: 0.0)).roundToInt() / 100f).coerceIn(0f, 1f)
    val level = remember { Animatable(if (animate && !FuelIntro.played) 0f else target) }
    LaunchedEffect(target, animate) {
        if (!animate) {
            level.snapTo(target)
        } else {
            level.animateTo(target, tween(if (FuelIntro.played) 600 else 1_200, easing = FastOutSlowInEasing))
        }
        if (levelPercent != null) FuelIntro.played = true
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

    val liquidColor = when {
        levelPercent == null -> colors.secondaryText
        low -> colors.danger
        warn -> colors.warning
        else -> colors.success
    }
    val pulse = rememberBlink(low, periodMs = 900)
    val liters = levelPercent?.let { it / 100.0 * RangeEstimator.CIVIC_2013_TANK_LITERS }

    // La tarjeta completa es el tanque: el líquido llena el fondo y el texto va encima.
    CivicCard(modifier.fillMaxWidth(), onClick = onClick, padding = 0.dp, accent = if (low) colors.danger else null) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val fill = level.value
                if (levelPercent != null && fill > 0f) {
                    val edge = w * fill
                    val amp = if (animate) w * 0.012f else 0f
                    val surface = Path().apply {
                        moveTo(0f, 0f)
                        val steps = 10
                        for (i in 0..steps) {
                            val y = h * i / steps
                            val x = edge + amp * sin((y / h * 2f * PI + phase * 5.0).toFloat())
                            lineTo(x, y)
                        }
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(
                        surface,
                        Brush.horizontalGradient(
                            listOf(liquidColor.copy(alpha = 0.10f), liquidColor.copy(alpha = 0.32f), liquidColor.copy(alpha = 0.55f)),
                            startX = 0f, endX = edge.coerceAtLeast(1f),
                        ),
                    )
                    // Borde brillante del nivel
                    drawLine(liquidColor, Offset(edge, 0f), Offset(edge, h), strokeWidth = 3.dp.toPx())
                    if (animate) {
                        // Destello que recorre el líquido cada ~3 s.
                        val t = (phase / 3f) % 1f
                        val x = -w * 0.3f + (edge + w * 0.3f) * t
                        clipRect(right = edge) {
                            drawRect(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent),
                                    startX = x, endX = x + w * 0.25f,
                                ),
                                Offset(x, 0f), Size(w * 0.25f, h),
                            )
                            // Burbujas que suben.
                            for (b in 0 until 4) {
                                val bp = ((phase * 0.5f + b * 0.27f) % 1f)
                                val bx = edge * (0.12f + 0.22f * b)
                                drawCircle(Color.White.copy(alpha = 0.22f * (1f - bp)), radius = 3.dp.toPx(), center = Offset(bx, h * (1f - bp)))
                            }
                        }
                    }
                }
                // Marcas de ¼, ½ y ¾ en la parte de abajo.
                for (q in 1..3) {
                    val x = w * q / 4f
                    drawLine(Color.White.copy(alpha = 0.3f), Offset(x, h * 0.78f), Offset(x, h), strokeWidth = 2f)
                }
                if (low) {
                    drawRect(colors.danger.copy(alpha = 0.6f * pulse), Offset.Zero, Size(w, h), style = Stroke(width = 3.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LocalGasStation, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (low) "Gasolina · RESERVA" else "Gasolina",
                        color = if (low) colors.danger else colors.secondaryText,
                        fontSize = 16.sp, fontWeight = if (low) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                        modifier = Modifier.graphicsLayer { alpha = pulse },
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            levelPercent?.let { "${it.roundToInt()}%" } ?: "N/D",
                            color = if (levelPercent == null) colors.secondaryText else colors.text,
                            fontSize = 28.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        )
                        if (liters != null) {
                            Spacer(Modifier.width(10.dp))
                            Text("≈ ${liters.roundToInt()} L", color = colors.text.copy(alpha = 0.75f), fontSize = 17.sp, maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

/** La animación de llenado se hace una vez por sesión, no cada vez que se vuelve a Inicio. */
private object FuelIntro {
    var played = false
}
