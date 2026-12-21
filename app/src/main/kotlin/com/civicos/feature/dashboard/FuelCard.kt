package com.civicos.feature.dashboard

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
import com.civicos.core.model.WarningEvaluator
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Indicador de gasolina tipo tanque: la tarjeta se llena de abajo hacia arriba
 * hasta el nivel real (al instante, sin animación de llenado) y la superficie
 * se mueve con dos olas suaves y burbujas. Verde, ámbar o rojo según el nivel;
 * en reserva el marco late en rojo. Se dibuja en un solo Canvas a ~30 fps y
 * queda quieto si las animaciones están apagadas.
 * Los litros que hay y los que faltan para llenar son una estimación con el
 * tamaño de tanque elegido en Ajustes.
 */
@Composable
fun FuelCard(
    levelPercent: Double?,
    tankLiters: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Versión grande de Inicio: % gigante, litros y autonomía. */
    large: Boolean = false,
    rangeText: String? = null,
) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val low = levelPercent != null && levelPercent <= WarningEvaluator.LOW_FUEL_PERCENT
    val warn = levelPercent != null && levelPercent <= WarningEvaluator.LOW_FUEL_PERCENT * 2

    // El nivel aparece al instante en su valor real; sólo la superficie del líquido se mueve.
    val level = ((levelPercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)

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
    val liters = levelPercent?.let { it / 100.0 * tankLiters }
    /** Litros que faltan para llenar el tanque (estimado). */
    val missing = liters?.let { (tankLiters - it).coerceAtLeast(0.0) }

    // La tarjeta completa es el tanque: el líquido llena el fondo y el texto va encima.
    CivicCard(modifier.fillMaxWidth(), onClick = onClick, padding = 0.dp, accent = if (low) colors.danger else null) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val fill = level
                if (levelPercent != null && fill > 0f) {
                    // Líquido que llena la tarjeta de abajo hacia arriba, con dos olas que se desplazan.
                    val surfaceY = h * (1f - fill)
                    val amp = if (animate) h * 0.045f else 0f
                    fun wave(speed: Float, length: Float, shift: Float, ampScale: Float): Path = Path().apply {
                        moveTo(0f, h)
                        val steps = 24
                        for (i in 0..steps) {
                            val x = w * i / steps
                            val y = surfaceY + amp * ampScale *
                                sin((x / (w * length) * 2f * PI + phase * speed * 2f * PI + shift).toFloat())
                            lineTo(x, y.coerceIn(0f, h))
                        }
                        lineTo(w, h)
                        close()
                    }
                    // Ola de atrás, más tenue y en sentido contrario.
                    drawPath(wave(-0.35f, 0.9f, 1.3f, 0.8f), liquidColor.copy(alpha = 0.18f))
                    // Ola de enfrente con degradado vertical.
                    drawPath(
                        wave(0.5f, 0.7f, 0f, 1f),
                        Brush.verticalGradient(
                            listOf(liquidColor.copy(alpha = 0.55f), liquidColor.copy(alpha = 0.22f)),
                            startY = surfaceY - amp, endY = h,
                        ),
                    )
                    if (animate) {
                        // Burbujas que suben dentro del líquido.
                        clipRect(top = surfaceY) {
                            for (b in 0 until 5) {
                                val bp = ((phase * 0.35f + b * 0.21f) % 1f)
                                val bx = w * (0.1f + 0.19f * b)
                                val by = h - (h - surfaceY) * bp
                                drawCircle(Color.White.copy(alpha = 0.25f * (1f - bp)), radius = 2.5.dp.toPx(), center = Offset(bx, by))
                            }
                        }
                    }
                }
                if (low) {
                    drawRect(colors.danger.copy(alpha = 0.6f * pulse), Offset.Zero, Size(w, h), style = Stroke(width = 3.dp.toPx()))
                }
            }
            if (large) {
                FuelLargeContent(levelPercent, liters, missing, low, pulse, rangeText)
            } else {
                Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LocalGasStation, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        // Arriba lo que falta para llenar (el ícono ya dice que es la gasolina);
                        // abajo el % y lo que hay. Dos renglones: caben en la altura fija de la tarjeta.
                        Text(
                            when {
                                missing == null -> "Gasolina"
                                low -> "RESERVA · faltan ≈ ${missing.roundToInt()} L"
                                else -> "Faltan ≈ ${missing.roundToInt()} L"
                            },
                            // Blanco suave: el gris se pierde sobre el líquido verde.
                            color = if (low) colors.danger else colors.text.copy(alpha = 0.9f),
                            fontSize = 16.sp, fontWeight = if (low) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1,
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
                                Text("hay ≈ ${liters.roundToInt()} L", color = colors.text.copy(alpha = 0.9f), fontSize = 17.sp, maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Contenido de la tarjeta grande de Inicio, encima del líquido. */
@Composable
private fun FuelLargeContent(
    levelPercent: Double?,
    liters: Double?,
    missing: Double?,
    low: Boolean,
    pulse: Float,
    rangeText: String?,
) {
    val colors = CivicTheme.colors
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocalGasStation, null, tint = Color.White, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (low) "RESERVA" else "GASOLINA",
                color = if (low) colors.danger else Color.White,
                fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = pulse },
            )
            if (rangeText != null) {
                Text(rangeText, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                levelPercent?.let { "${it.roundToInt()}" } ?: "N/D",
                color = if (levelPercent == null) colors.secondaryText else Color.White,
                fontSize = 76.sp, fontWeight = FontWeight.Black, maxLines = 1, lineHeight = 76.sp,
            )
            if (levelPercent != null) {
                Text("%", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp, start = 2.dp))
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 10.dp)) {
                if (liters != null) Text("hay ≈ ${liters.roundToInt()} L", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (missing != null) Text("faltan ≈ ${missing.roundToInt()} L", color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp, maxLines = 1)
            }
        }
    }
}
