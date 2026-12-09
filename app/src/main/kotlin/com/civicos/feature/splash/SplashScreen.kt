package com.civicos.feature.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.BuildConfig
import com.civicos.core.designsystem.CivicTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pantalla de bienvenida animada (~2.4 s). */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val colors = CivicTheme.colors
    val progress = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val spacing = remember { Animatable(24f) }
    val spin by rememberInfiniteTransition(label = "spin").animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "angle",
    )

    LaunchedEffect(Unit) {
        launch { textAlpha.animateTo(1f, tween(900)) }
        launch { spacing.animateTo(8f, tween(1400, easing = FastOutSlowInEasing)) }
        progress.animateTo(1f, tween(2000, easing = FastOutSlowInEasing))
        delay(350)
        onFinished()
    }

    Box(
        Modifier.fillMaxSize().background(
            Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.18f), colors.background), radius = 900f),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(150.dp)) {
                val stroke = 6.dp.toPx()
                val inset = stroke
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(colors.outline, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, colors.primary)),
                    spin, 300f * progress.value, false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                drawCircle(colors.primary.copy(alpha = 0.12f * progress.value), radius = size.minDimension * 0.32f)
            }
            Spacer(Modifier.height(28.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.text, fontWeight = FontWeight.Bold)) { append("CIVIC ") }
                    withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.Light)) { append("OS") }
                },
                fontSize = 44.sp,
                letterSpacing = spacing.value.sp,
                modifier = Modifier.alpha(textAlpha.value),
            )
            Text(
                "SMART VEHICLE SYSTEM",
                color = colors.secondaryText,
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 4.sp,
                modifier = Modifier.alpha(textAlpha.value),
            )
            Spacer(Modifier.height(32.dp))
            Box(Modifier.width(240.dp).height(3.dp).background(colors.outline)) {
                Box(Modifier.fillMaxWidth(progress.value).height(3.dp).background(colors.primary))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Honda Civic LX 2013 · v${BuildConfig.VERSION_NAME}",
                color = colors.secondaryText.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
