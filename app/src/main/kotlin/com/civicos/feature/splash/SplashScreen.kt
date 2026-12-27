package com.civicos.feature.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.CockpitBackground
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.SweepArch
import com.civicos.core.designsystem.figureStyle
import kotlinx.coroutines.delay

/** Bienvenida: el mismo arco del tablero barre una vez y deja el nombre. */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val colors = CivicTheme.colors
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1300, easing = FastOutSlowInEasing))
        delay(350)
        onFinished()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CockpitBackground(vivid = true, Modifier.fillMaxSize())
        Box(Modifier.width(900.dp).height(360.dp)) {
            // La lectura ya viene animada: el arco sólo la dibuja.
            CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                SweepArch(fraction = progress.value, marks = emptyList(), modifier = Modifier.fillMaxSize())
            }
            Column(
                Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = progress.value },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Civic OS", color = colors.text, style = figureStyle(108.sp))
                Text("Honda Civic LX 2013", color = colors.secondaryText, fontSize = 22.sp)
            }
        }
    }
}
