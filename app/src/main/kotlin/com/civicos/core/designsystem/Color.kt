package com.civicos.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.civicos.core.model.Severity

/** Colores que no cambian con el modo de manejo. */
object CivicPalette {
    /** Rojo Honda: el destello al entrar a Sport. */
    val SportRed = Color(0xFFD9152A)
    /** Blanco «Championship White» de los Type R. */
    val ChampionshipWhite = Color(0xFFFFF1DC)
}

/** Texto legible encima de [fill]: tinta oscura sobre colores claros y blanco sobre oscuros. */
fun contentOn(fill: Color): Color = if (fill.luminance() > 0.32f) Color(0xFF10161D) else Color.White

@Immutable
data class CivicColors(
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val outline: Color,
    val primary: Color,
    val accent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val text: Color,
    val secondaryText: Color,
    val carBody: Color,
    val carHighlight: Color,
    val isDark: Boolean,
    /** Luz ambiental: fondo, orillas y filo de la barra. */
    val glow: Color,
    /** true en la cabina roja de Sport. */
    val isSport: Boolean = false,
) {
    fun severity(severity: Severity): Color = when (severity) {
        Severity.OK -> success
        Severity.WARNING -> warning
        Severity.DANGER -> danger
        Severity.UNKNOWN -> secondaryText
    }
}

/** Confort de noche: cabina negra con luz roja, como las primeras versiones. */
val DarkCivicColors = CivicColors(
    background = Color(0xFF08090C),
    surface = Color(0xFF050608),
    card = Color(0xFF14161C),
    cardElevated = Color(0xFF242731),
    outline = Color(0xFF454A58),
    primary = Color(0xFFFF2E3E),
    accent = Color(0xFF8FD0FF),
    success = Color(0xFF4FE39A),
    warning = Color(0xFFFFC24B),
    danger = Color(0xFFFF7A4D),
    text = Color(0xFFF6F7F9),
    secondaryText = Color(0xFFABB1BE),
    carBody = Color(0xFF0B0E12),
    carHighlight = Color(0xFF3A3F4A),
    isDark = true,
    glow = Color(0xFFFF1F33),
)

/** Confort de día. */
val LightCivicColors = CivicColors(
    background = Color(0xFFE6E8EC),
    surface = Color(0xFFD6D9DF),
    card = Color(0xFFF4F5F7),
    cardElevated = Color(0xFFFFFFFF),
    outline = Color(0xFFB0B5C0),
    primary = Color(0xFFC21528),
    accent = Color(0xFF0A5FA8),
    success = Color(0xFF0B7A4B),
    warning = Color(0xFF8F5B00),
    danger = Color(0xFFB23A00),
    text = Color(0xFF12151B),
    secondaryText = Color(0xFF4C5361),
    carBody = Color(0xFF14181E),
    carHighlight = Color(0xFF5A6B82),
    isDark = false,
    glow = Color(0xFFD9152A),
)

/** Sport de noche: la cabina completa en rojo y las cifras en blanco. */
val SportDarkColors = CivicColors(
    background = Color(0xFF4B0710),
    surface = Color(0xFF350409),
    card = Color(0xFF6B0E1A),
    cardElevated = Color(0xFF871925),
    outline = Color(0xFFA83743),
    primary = Color(0xFFFFF1DC),
    accent = Color(0xFFFFC24B),
    success = Color(0xFF7FE3AE),
    warning = Color(0xFFFFC24B),
    danger = Color(0xFFFF9A8C),
    text = Color(0xFFFFF6EA),
    secondaryText = Color(0xFFEDB9AF),
    carBody = Color(0xFF0B0E12),
    carHighlight = Color(0xFF3A3F4A),
    isDark = true,
    glow = Color(0xFFFF4A55),
    isSport = true,
)

/** Sport de día: rojo Honda pleno. */
val SportLightColors = CivicColors(
    background = Color(0xFFB90E22),
    surface = Color(0xFF9E0A1B),
    card = Color(0xFFA30B1D),
    cardElevated = Color(0xFF8C0817),
    outline = Color(0xFFE2606C),
    primary = Color(0xFFFFF1DC),
    accent = Color(0xFFFFD57A),
    success = Color(0xFFA6F0C8),
    warning = Color(0xFFFFD57A),
    danger = Color(0xFFFFC9C0),
    text = Color(0xFFFFFFFF),
    secondaryText = Color(0xFFFFDDD6),
    carBody = Color(0xFF14181E),
    carHighlight = Color(0xFF5A6B82),
    isDark = true,
    glow = Color(0xFFFF9C97),
    isSport = true,
)

val LocalCivicColors = staticCompositionLocalOf { DarkCivicColors }
