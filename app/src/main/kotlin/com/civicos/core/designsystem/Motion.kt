package com.civicos.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Animaciones activadas (Ajustes > Apariencia). Todas las animaciones de
 * Civic OS consultan este valor y, si está apagado, muestran el estado final
 * sin movimiento. Las animaciones están pensadas para el GPU modesto del
 * estéreo (RK3326): sólo dibujan en Canvas o capas, sin recomponer pantallas.
 */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

/** Estado de la presentación inicial: se reproduce una sola vez por arranque de la app. */
object IntroState {
    var played: Boolean = false

    /**
     * Cambia cada vez que el estéreo despierta (pantalla encendida tras apagarse
     * con el ACC). La pantalla de inicio se reconstruye con este valor para
     * repetir la presentación aunque la app nunca se haya cerrado.
     */
    var wakeEpoch by mutableIntStateOf(0)
        private set

    fun onScreenWake() {
        played = false
        lastEngineRunning = null
        wakeEpoch++
    }

    /** Último estado conocido del motor, para detectar el arranque. */
    var lastEngineRunning: Boolean? = null
}

/**
 * Pulso de 0..1 para alertas que parpadean. Devuelve 1 (fijo) si [active] es
 * falso o las animaciones están apagadas.
 */
@Composable
fun rememberBlink(active: Boolean, periodMs: Int = 700): Float {
    if (!active || !LocalAnimationsEnabled.current) return 1f
    val transition = rememberInfiniteTransition(label = "blink")
    val value by transition.animateFloat(
        initialValue = 1f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Reverse),
        label = "blinkAlpha",
    )
    return value
}

/**
 * Conteo ascendente: la primera vez que llega un valor, sube desde 0 hasta él
 * en ~0.9 s; después sigue al valor real sin retraso. Null se conserva como
 * null (N/D nunca se anima).
 */
@Composable
fun rememberCountUp(target: Double?, durationMs: Int = 900): Double? {
    val enabled = LocalAnimationsEnabled.current
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    var started by remember { mutableStateOf(false) }
    val hasValue = target != null
    LaunchedEffect(hasValue, enabled) {
        if (!enabled) {
            progress.snapTo(1f)
        } else if (hasValue && !started) {
            started = true
            progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
        }
    }
    return target?.let { it * progress.value }
}
