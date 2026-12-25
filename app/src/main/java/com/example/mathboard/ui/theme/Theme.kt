package com.example.mathboard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * App theme: Léon's unified gui-design tokens (see the gui-design skill),
 * mapped onto Material3. One accent, no dynamic colour, no stock palette.
 *
 * Dark is the default; light is the same layout with light tokens. The OS
 * preference decides when it can be detected ([isSystemInDarkTheme]).
 *
 * The canvas itself stays light "paper" in both themes: existing boards are
 * mostly black ink, which would vanish on a dark board. Only the chrome
 * (bars, dialogs, board list) follows this theme.
 */

// Dark tokens
private val DarkBg = Color(0xFF16171B)
private val DarkSurface = Color(0xFF1E2026)
private val DarkSurface2 = Color(0xFF262933)
private val DarkBorder = Color(0xFF333743)
private val DarkText = Color(0xFFEDEEF2)
private val DarkMuted = Color(0xFFA3A9B8)
private val DarkAccent = Color(0xFF8B9DFF)
private val DarkOnAccent = Color(0xFF10131F)
private val DarkDanger = Color(0xFFF28B82)

// Light tokens
private val LightBg = Color(0xFFF4F5F7)
private val LightSurface = Color(0xFFFFFFFF)
private val LightSurface2 = Color(0xFFECEEF2)
private val LightBorder = Color(0xFFD8DBE2)
private val LightText = Color(0xFF1B1D23)
private val LightMuted = Color(0xFF5F6675)
private val LightAccent = Color(0xFF4F6BED)
private val LightOnAccent = Color(0xFFFFFFFF)
private val LightDanger = Color(0xFFC0392B)

private val DarkColors = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkOnAccent,
    primaryContainer = DarkSurface2,
    onPrimaryContainer = DarkAccent,
    secondary = DarkMuted,
    onSecondary = DarkBg,
    secondaryContainer = DarkSurface2,
    onSecondaryContainer = DarkAccent,
    tertiary = DarkMuted,
    onTertiary = DarkBg,
    background = DarkBg,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurface2,
    onSurfaceVariant = DarkMuted,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurface2,
    surfaceContainerHighest = DarkSurface2,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkDanger,
    onError = DarkBg,
)

private val LightColors = lightColorScheme(
    primary = LightAccent,
    onPrimary = LightOnAccent,
    primaryContainer = LightSurface2,
    onPrimaryContainer = LightAccent,
    secondary = LightMuted,
    onSecondary = LightSurface,
    secondaryContainer = LightSurface2,
    onSecondaryContainer = LightAccent,
    tertiary = LightMuted,
    onTertiary = LightSurface,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurface2,
    onSurfaceVariant = LightMuted,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurface2,
    surfaceContainerHighest = LightSurface2,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = LightDanger,
    onError = LightSurface,
)

/** Radius scale from the skill: chips 7, controls 9, cards/dialogs 14. */
private val MathBoardShapes = Shapes(
    extraSmall = RoundedCornerShape(7.dp),
    small = RoundedCornerShape(9.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

/**
 * Type scale from the skill: body 13, secondary 12, section title 15
 * semibold, app title 20 semibold. Inter is not bundled, so the system
 * sans is used, as the skill allows.
 */
private val MathBoardTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
)

@Composable
fun MathBoardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = MathBoardShapes,
        typography = MathBoardTypography,
        content = content,
    )
}
