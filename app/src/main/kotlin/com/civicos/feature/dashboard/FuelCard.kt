package com.civicos.feature.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
 * Indicador de gasolina tipo tanque: el líquido se llena al aparecer, su
 * borde se mece como gasolina, un brillo lo recorre y cambia de verde a ámbar
 * y rojo según el nivel. En reserva el marco late en rojo. Todo se dibuja en
 * un solo Canvas a ~30 fps (sólo si las animaciones están activas).
 * Los litros son una estimación con el tanque de 50 L del Civic 2013.
 */
@Composable
fun FuelCard(levelPercent: Double?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val low = levelPercent != null && levelPercent <= WarningEvaluator.LOW_FUEL_PERCENT
    val warn = levelPercent != null && levelPercent <= WarningEvaluator.LOW_FUEL_PERCENT * 2

    // Nivel animado: se llena desde 0 la primera vez y luego sigue suave al valor real.
    val level = remember { Animatable(0f) }
    val target = ((levelPercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
    LaunchedEffect(target, animate) {
        if (!animate) level.snapTo(target) else level.animateTo(target, tween(1_100, easing = FastOutSlowInEasing))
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

    CivicCard(modifier.fillMaxWidth(), onClick = onClick, padding = 12.dp, accent = if (low) colors.danger else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocalGasStation, null, tint = liquidColor, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(8.dp))
            Text("Gasolina", color = colors.secondaryText, fontSize = 16.sp, modifier = Modifier.weight(1f))
            val liters = levelPercent?.let { it / 100.0 * RangeEstimator.CIVIC_2013_TANK_LITERS }
            Text(
                if (low) "RESERVA" else liters?.let { "≈ ${it.roundToInt()} L" } ?: "",
                color = if (low) colors.danger else colors.secondaryText,
                fontSize = 16.sp, fontWeight = if (low) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.graphicsLayer { alpha = pulse },
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height - 14.dp.toPx() // espacio para E ½ F
                val r = CornerRadius(h * 0.32f)
                val tank = RoundRect(0f, 0f, w, h, r)
                val tankPath = Path().apply { addRoundRect(tank) }

                // Fondo del tanque
                drawRoundRect(colors.surface, Offset.Zero, Size(w, h), r)

                val fill = level.value
                if (levelPercent != null && fill > 0f) {
                    clipPath(tankPath) {
                        val edge = w * fill
                        // Borde del líquido ondulado (se mece suave).
                        val amp = if (animate) h * 0.06f else 0f
                        val surface = Path().apply {
                            moveTo(0f, 0f)
                            val steps = 12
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
                                listOf(lerp(liquidColor, Color.Black, 0.55f), liquidColor, lerp(liquidColor, Color.White, 0.25f)),
                                startX = 0f, endX = edge.coerceAtLeast(1f),
                            ),
                        )
                        // Brillo superior tipo vidrio.
                        drawRect(
                            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), 0f, h * 0.5f),
                            Offset.Zero, Size(edge, h * 0.5f),
                        )
                        // Destello que recorre el líquido cada ~3 s.
                        if (animate) {
                            val t = (phase / 3f) % 1f
                            val x = -w * 0.3f + (edge + w * 0.3f) * t
                            drawRect(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                                    startX = x, endX = x + w * 0.25f,
                                ),
                                Offset(x, 0f), Size(w * 0.25f, h),
                            )
                            // Burbujas pequeñas que suben.
                            for (b in 0 until 4) {
                                val bp = ((phase * 0.6f + b * 0.27f) % 1f)
                                val bx = edge * (0.15f + 0.22f * b)
                                if (bx < edge - 6f) {
                                    drawCircle(Color.White.copy(alpha = 0.25f * (1f - bp)), radius = h * 0.05f, center = Offset(bx, h * (1f - bp)))
                                }
                            }
                        }
                    }
                    // Resplandor del nivel bajo el tanque.
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, liquidColor.copy(alpha = 0.35f)), 0f, w * fill),
                        Offset(0f, h + 2.dp.toPx()), Size(w * fill, 3.dp.toPx()), CornerRadius(2f),
                    )
                }

                // Marcas de cuartos
                for (q in 1..3) {
                    val x = w * q / 4f
                    drawLine(Color.White.copy(alpha = 0.35f), Offset(x, h * 0.72f), Offset(x, h), strokeWidth = 2f)
                }
                // Marco (late en rojo en reserva)
                val frame = if (low) colors.danger.copy(alpha = 0.4f + 0.6f * pulse) else colors.outline
                drawRoundRect(frame, Offset.Zero, Size(w, h), r, style = Stroke(width = if (low) 3.dp.toPx() else 1.5.dp.toPx()))
            }
            // Porcentaje grande sobre el tanque
            Text(
                levelPercent?.let { "${(level.value * 100).roundToInt()}%" } ?: "N/D",
                color = if (levelPercent == null) colors.secondaryText else Color.White,
                fontSize = 30.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp, bottom = 14.dp),
            )
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                Text("E", color = if (low) colors.danger else colors.secondaryText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("½", color = colors.secondaryText, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text("F", color = colors.secondaryText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
