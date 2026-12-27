package com.civicos.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.civicos.core.model.Severity

/** Colores que no cambian con el modo de manejo. */
object CivicPalette {
    /** Rojo Honda: invita a entrar a Sport. */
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

/** Confort de noche: cabina azul. */
val DarkCivicColors = CivicColors(
    background = Color(0xFF0F2238),
    surface = Color(0xFF0B1A2C),
    card = Color(0xFF17314E),
    cardElevated = Color(0xFF214264),
    outline = Color(0xFF35597F),
    primary = Color(0xFF5CB8FF),
    accent = Color(0xFF5CB8FF),
    success = Color(0xFF62E0A1),
    warning = Color(0xFFFFC24B),
    danger = Color(0xFFFF7B6E),
    text = Color(0xFFF2F6FA),
    secondaryText = Color(0xFFA9C0D6),
    carBody = Color(0xFF0B0E12),
    carHighlight = Color(0xFF3A3F4A),
    isDark = true,
)

/** Confort de día. */
val LightCivicColors = CivicColors(
    background = Color(0xFFDCE7F1),
    surface = Color(0xFFCAD9E7),
    card = Color(0xFFF5F9FC),
    cardElevated = Color(0xFFE3ECF5),
    outline = Color(0xFFA9BED2),
    primary = Color(0xFF0A5FA8),
    accent = Color(0xFF0A5FA8),
    success = Color(0xFF0B7A4B),
    warning = Color(0xFF8F5B00),
    danger = Color(0xFFBF2A22),
    text = Color(0xFF0C1D30),
    secondaryText = Color(0xFF425A73),
    carBody = Color(0xFF14181E),
    carHighlight = Color(0xFF5A6B82),
    isDark = false,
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
    isSport = true,
)

val LocalCivicColors = staticCompositionLocalOf { DarkCivicColors }
