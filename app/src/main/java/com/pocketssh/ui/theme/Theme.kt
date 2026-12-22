package com.pocketssh.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PocketDarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    primaryContainer = AccentDim,
    onPrimaryContainer = OnInk,
    secondary = Accent,
    onSecondary = Ink,
    background = Ink,
    onBackground = OnInk,
    surface = Surface1,
    onSurface = OnInk,
    surfaceVariant = Surface2,
    onSurfaceVariant = OnInkMuted,
    outline = OutlineDim,
    error = ErrorRed,
    onError = Ink,
)

private val PocketTypography = Typography()

@Composable
fun PocketSshTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Dark-first: always use the dark scheme for now (light theme is not an MVP goal).
    MaterialTheme(
        colorScheme = PocketDarkColors,
        typography = PocketTypography,
        content = content,
    )
}
