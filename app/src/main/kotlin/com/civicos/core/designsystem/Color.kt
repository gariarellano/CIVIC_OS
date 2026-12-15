package com.civicos.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.civicos.core.model.Severity

/** Paleta Civic OS (modo oscuro por defecto). */
object CivicPalette {
    val Background = Color(0xFF020203)
    val Surface = Color(0xFF09090B)
    val Card = Color(0xFF0D0A0C)
    /** Rojo neón del diseño HUD (v0.8). */
    val Primary = Color(0xFFFF1F2D)
    /** Azul eléctrico original: se conserva para gráficas y estados informativos. */
    val Accent = Color(0xFF329BFF)
    val Success = Color(0xFF39E58C)
    val Warning = Color(0xFFFFB020)
    val Danger = Color(0xFFFF4545)
    val Text = Color(0xFFFFFFFF)
    val SecondaryText = Color(0xFFA7ADB8)
    val Outline = Color(0xFF3A1D22)
    val CarBody = Color(0xFF0B0E12)
}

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
) {
    fun severity(severity: Severity): Color = when (severity) {
        Severity.OK -> success
        Severity.WARNING -> warning
        Severity.DANGER -> danger
        Severity.UNKNOWN -> secondaryText
    }
}

val DarkCivicColors = CivicColors(
    background = CivicPalette.Background,
    surface = CivicPalette.Surface,
    card = CivicPalette.Card,
    cardElevated = Color(0xFF1A1114),
    outline = CivicPalette.Outline,
    primary = CivicPalette.Primary,
    accent = CivicPalette.Accent,
    success = CivicPalette.Success,
    warning = CivicPalette.Warning,
    danger = CivicPalette.Danger,
    text = CivicPalette.Text,
    secondaryText = CivicPalette.SecondaryText,
    carBody = CivicPalette.CarBody,
    carHighlight = Color(0xFF3A3F4A),
    isDark = true,
)

val LightCivicColors = CivicColors(
    background = Color(0xFFE9EEF4),
    surface = Color(0xFFF6F8FB),
    card = Color(0xFFFFFFFF),
    cardElevated = Color(0xFFF0F4F9),
    outline = Color(0xFFD3DCE6),
    primary = Color(0xFFC8102E),
    accent = Color(0xFF1A7FE0),
    success = Color(0xFF13A862),
    warning = Color(0xFFD98A00),
    danger = Color(0xFFE02F2F),
    text = Color(0xFF0B1220),
    secondaryText = Color(0xFF52627A),
    carBody = Color(0xFF14181E),
    carHighlight = Color(0xFF5A6B82),
    isDark = false,
)

val LocalCivicColors = staticCompositionLocalOf { DarkCivicColors }
