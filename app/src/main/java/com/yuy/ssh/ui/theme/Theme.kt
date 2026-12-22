package com.yuy.ssh.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun fromName(n: String?): ThemeMode = entries.firstOrNull { it.name == n } ?: SYSTEM
    }
}

private val DarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    primaryContainer = AccentDim,
    onPrimaryContainer = OnInk,
    secondary = Accent,
    onSecondary = Ink,
    secondaryContainer = Surface2,
    onSecondaryContainer = OnInk,
    tertiary = Color(0xFF7FB6FF),
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF1B3A5C),
    onTertiaryContainer = OnInk,
    background = Ink,
    onBackground = OnInk,
    surface = Surface1,
    onSurface = OnInk,
    surfaceVariant = Surface2,
    onSurfaceVariant = OnInkMuted,
    surfaceTint = Accent,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface2,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = OutlineDim,
    outline = OutlineDim,
    outlineVariant = Color(0xFF22303D),
    error = ErrorRed,
    onError = Ink,
    errorContainer = Color(0xFF5C1F1F),
    onErrorContainer = OnInk,
    inverseSurface = OnInk,
    inverseOnSurface = Ink,
    inversePrimary = AccentDim,
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = LightAccentDim,
    onPrimaryContainer = LightOnBg,
    secondary = LightAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5EEE6),
    onSecondaryContainer = Color(0xFF0A3B30),
    tertiary = Color(0xFF2F6FBF),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6E6FA),
    onTertiaryContainer = Color(0xFF0B2C4E),
    background = LightBg,
    onBackground = LightOnBg,
    surface = LightSurface1,
    onSurface = LightOnBg,
    surfaceVariant = LightSurface2,
    onSurfaceVariant = LightOnBgMuted,
    surfaceTint = LightAccent,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFCFD),
    surfaceContainer = LightSurface2,
    surfaceContainerHigh = Color(0xFFE2EAF0),
    surfaceContainerHighest = Color(0xFFD8E2EA),
    outline = LightOutline,
    outlineVariant = Color(0xFFDCE5EC),
    error = LightErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF2C333A),
    inverseOnSurface = Color(0xFFF0F3F6),
    inversePrimary = LightAccentDim,
    scrim = Color(0xFF000000),
)

internal fun lightColorsForTest() = LightColors
internal fun darkColorsForTest() = DarkColors

private val AppTypography = Typography()

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.sm),
    small = RoundedCornerShape(Radius.sm),
    medium = RoundedCornerShape(Radius.md),
    large = RoundedCornerShape(Radius.lg),
    extraLarge = RoundedCornerShape(Radius.lg),
)

/** App theme supporting dark / light / follow-system. */
@Composable
fun YuySshTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
