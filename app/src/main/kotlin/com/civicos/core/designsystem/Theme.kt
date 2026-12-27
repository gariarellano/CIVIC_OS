package com.civicos.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Cifras del tablero: la condensada del sistema (Roboto Condensed en casi todos los
 * estéreos). Caben números enormes sin robar ancho.
 */
val FigureFamily = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium, FontStyle.Italic),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold, FontStyle.Italic),
)

/** Estilo de cifra grande. En Sport se inclina, como los instrumentos de los Type R. */
@Composable
@ReadOnlyComposable
fun figureStyle(size: TextUnit, weight: FontWeight = FontWeight.Bold): TextStyle = TextStyle(
    fontFamily = FigureFamily, fontWeight = weight, fontSize = size, lineHeight = size,
    fontStyle = if (LocalCivicColors.current.isSport) FontStyle.Italic else FontStyle.Normal,
    fontFeatureSettings = "tnum",
)

private val CivicTypography = Typography(
    displayLarge = TextStyle(fontFamily = FigureFamily, fontWeight = FontWeight.Bold, fontSize = 80.sp),
    displayMedium = TextStyle(fontFamily = FigureFamily, fontWeight = FontWeight.Bold, fontSize = 56.sp),
    headlineMedium = TextStyle(fontFamily = FigureFamily, fontWeight = FontWeight.Bold, fontSize = 38.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 25.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 20.sp),
    bodyLarge = TextStyle(fontSize = 19.sp),
    bodyMedium = TextStyle(fontSize = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 19.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 17.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp),
)

@Composable
fun CivicOsTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkCivicColors else LightCivicColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.primary, onPrimary = contentOn(colors.primary),
            background = colors.background, onBackground = colors.text,
            surface = colors.surface, onSurface = colors.text,
            surfaceVariant = colors.card, onSurfaceVariant = colors.secondaryText,
            error = colors.danger, outline = colors.outline,
        )
    } else {
        lightColorScheme(
            primary = colors.primary, onPrimary = contentOn(colors.primary),
            background = colors.background, onBackground = colors.text,
            surface = colors.surface, onSurface = colors.text,
            surfaceVariant = colors.cardElevated, onSurfaceVariant = colors.secondaryText,
            error = colors.danger, outline = colors.outline,
        )
    }
    CompositionLocalProvider(LocalCivicColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = CivicTypography, content = content)
    }
}

object CivicTheme {
    val colors: CivicColors
        @Composable @ReadOnlyComposable
        get() = LocalCivicColors.current
}
