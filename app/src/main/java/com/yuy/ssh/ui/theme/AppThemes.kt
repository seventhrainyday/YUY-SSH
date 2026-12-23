package com.yuy.ssh.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * A full app theme (5B): light + dark color schemes, a wallpaper gradient for the glass
 * material system, and paired terminal themes used when "terminal follows app theme" is on.
 */
data class AppThemeSpec(
    val id: String,
    val label: String,
    /** Gradient stops for the glass wallpaper (dark / light). Empty = plain solid theme. */
    val wallpaper: List<Color>,
    val wallpaperLight: List<Color> = wallpaper,
    val light: ColorScheme,
    val dark: ColorScheme,
    /** Only a dark scheme (the app forces dark mode for this theme). */
    val darkOnly: Boolean = false,
    /** Whether glass material (translucency/blur/borders) is used for this theme. */
    val glass: Boolean = true,
    val terminalLight: String,
    val terminalDark: String,
)

object AppThemes {

    // ---- scheme builders (complete role set: no Material default purple may leak) ----
    private fun light(
        primary: Color, onPrimary: Color, container: Color, onContainer: Color,
        bg: Color, surface: Color, onSurface: Color, onSurfaceVariant: Color,
        outline: Color, outlineVariant: Color, tertiary: Color, tertiaryContainer: Color,
    ): ColorScheme = lightColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = primary, onSecondary = onPrimary,
        secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = tertiary, onTertiary = Color.White,
        tertiaryContainer = tertiaryContainer, onTertiaryContainer = onContainer,
        background = bg, onBackground = onSurface,
        surface = surface, onSurface = onSurface,
        surfaceVariant = surface, onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = bg,
        surfaceContainer = surface,
        surfaceContainerHigh = outlineVariant,
        surfaceContainerHighest = outlineVariant,
        outline = outline, outlineVariant = outlineVariant,
        error = Color(0xFFC62828), onError = Color.White,
        errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
        inverseSurface = Color(0xFF2C333A), inverseOnSurface = Color(0xFFF0F3F6),
        inversePrimary = container,
        scrim = Color(0xFF000000),
    )

    private fun dark(
        primary: Color, onPrimary: Color, container: Color, onContainer: Color,
        bg: Color, surface: Color, onSurface: Color, onSurfaceVariant: Color,
        outline: Color, outlineVariant: Color, tertiary: Color, tertiaryContainer: Color,
    ): ColorScheme = darkColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = primary, onSecondary = onPrimary,
        secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = tertiary, onTertiary = Color(0xFF0B1020),
        tertiaryContainer = tertiaryContainer, onTertiaryContainer = onContainer,
        background = bg, onBackground = onSurface,
        surface = surface, onSurface = onSurface,
        surfaceVariant = surface, onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = outlineVariant,
        surfaceContainerHighest = outline,
        outline = outline, outlineVariant = outlineVariant,
        error = Color(0xFFFF6B6B), onError = Color(0xFF1B0B0B),
        errorContainer = Color(0xFF5C1F1F), onErrorContainer = onSurface,
        inverseSurface = onSurface, inverseOnSurface = bg,
        inversePrimary = container,
        scrim = Color(0xFF000000),
    )

    // ---- 墨夜青 (existing default) ----
    private val inkLight = light(
        primary = Color(0xFF0C7D63), onPrimary = Color.White,
        container = Color(0xFFBFE8DC), onContainer = Color(0xFF111820),
        bg = Color(0xFFF5F7F9), surface = Color(0xFFFFFFFF), onSurface = Color(0xFF111820),
        onSurfaceVariant = Color(0xFF5A6773), outline = Color(0xFFC9D4DD), outlineVariant = Color(0xFFDCE5EC),
        tertiary = Color(0xFF2F6FBF), tertiaryContainer = Color(0xFFD6E6FA),
    )
    private val inkDark = dark(
        primary = Color(0xFF35C4A0), onPrimary = Color(0xFF0B0F14),
        container = Color(0xFF16624F), onContainer = Color(0xFFE6EDF3),
        bg = Color(0xFF0B0F14), surface = Color(0xFF131A22), onSurface = Color(0xFFE6EDF3),
        onSurfaceVariant = Color(0xFF9AA7B4), outline = Color(0xFF2C3A47), outlineVariant = Color(0xFF22303D),
        tertiary = Color(0xFF7FB6FF), tertiaryContainer = Color(0xFF1B3A5C),
    )

    // ---- 26清新 (light glass, sky-blue -> pink-purple wallpaper) ----
    private val freshLight = light(
        primary = Color(0xFF2563EB), onPrimary = Color.White,
        container = Color(0xFFD7E7FF), onContainer = Color(0xFF0B2545),
        bg = Color(0xFFEAF2FF), surface = Color(0xFFFFFFFF), onSurface = Color(0xFF101B2D),
        onSurfaceVariant = Color(0xFF4C5D75), outline = Color(0xFFBFD0E6), outlineVariant = Color(0xFFDCE8F8),
        tertiary = Color(0xFFB04AB8), tertiaryContainer = Color(0xFFF3DAF7),
    )
    private val freshDark = dark(
        primary = Color(0xFF8AB8FF), onPrimary = Color(0xFF0A1A33),
        container = Color(0xFF1E3A66), onContainer = Color(0xFFE8F0FF),
        bg = Color(0xFF0B1220), surface = Color(0xFF121B2E), onSurface = Color(0xFFE8F0FF),
        onSurfaceVariant = Color(0xFF9FB0C8), outline = Color(0xFF2B3B57), outlineVariant = Color(0xFF1E2B42),
        tertiary = Color(0xFFE3A4EE), tertiaryContainer = Color(0xFF44204C),
    )

    // ---- 液态夜 (dark glass, deep green-black / ink-blue wallpaper) ----
    private val liquidDark = dark(
        primary = Color(0xFF5BE0B0), onPrimary = Color(0xFF04140F),
        container = Color(0xFF134E3F), onContainer = Color(0xFFDFFFF4),
        bg = Color(0xFF04140F), surface = Color(0xFF0A1C1A), onSurface = Color(0xFFE3FFF6),
        onSurfaceVariant = Color(0xFF9BC2B7), outline = Color(0xFF1E3B36), outlineVariant = Color(0xFF14302B),
        tertiary = Color(0xFF7FB6FF), tertiaryContainer = Color(0xFF12304F),
    )

    // ---- 樱花 (light + dark) ----
    private val sakuraLight = light(
        primary = Color(0xFFC93F7E), onPrimary = Color.White,
        container = Color(0xFFFBD3E6), onContainer = Color(0xFF3A0F26),
        bg = Color(0xFFFFF2F9), surface = Color(0xFFFFFFFF), onSurface = Color(0xFF2E1220),
        onSurfaceVariant = Color(0xFF6F4E60), outline = Color(0xFFEBC4D8), outlineVariant = Color(0xFFF6DCEA),
        tertiary = Color(0xFF7C5CBF), tertiaryContainer = Color(0xFFE7DBFB),
    )
    private val sakuraDark = dark(
        primary = Color(0xFFFF8FC7), onPrimary = Color(0xFF3A0F26),
        container = Color(0xFF5E2346), onContainer = Color(0xFFFFE3F1),
        bg = Color(0xFF1A0A14), surface = Color(0xFF24101E), onSurface = Color(0xFFFFE9F5),
        onSurfaceVariant = Color(0xFFC9A6BA), outline = Color(0xFF3D2233), outlineVariant = Color(0xFF2E1826),
        tertiary = Color(0xFFC9B3FF), tertiaryContainer = Color(0xFF33235A),
    )

    // ---- 深海 (dark only, blue-purple wallpaper) ----
    private val deepDark = dark(
        primary = Color(0xFF7FA8FF), onPrimary = Color(0xFF08142E),
        container = Color(0xFF1B2F5C), onContainer = Color(0xFFE3ECFF),
        bg = Color(0xFF060E22), surface = Color(0xFF0C1730), onSurface = Color(0xFFE6EEFF),
        onSurfaceVariant = Color(0xFF9FB2D6), outline = Color(0xFF1F2F52), outlineVariant = Color(0xFF162341),
        tertiary = Color(0xFFB49CFF), tertiaryContainer = Color(0xFF2A2358),
    )

    // ---- 纯净 (plain fallback: no wallpaper, no blur; dark = AMOLED black) ----
    private val plainDark = dark(
        primary = Color(0xFF35C4A0), onPrimary = Color(0xFF000000),
        container = Color(0xFF123B32), onContainer = Color(0xFFE6EDF3),
        bg = Color(0xFF000000), surface = Color(0xFF0A0A0A), onSurface = Color(0xFFEDEDED),
        onSurfaceVariant = Color(0xFF9A9A9A), outline = Color(0xFF242424), outlineVariant = Color(0xFF1A1A1A),
        tertiary = Color(0xFF7FB6FF), tertiaryContainer = Color(0xFF16283F),
    )

    val all: List<AppThemeSpec> = listOf(
        AppThemeSpec(
            id = "ink", label = "墨夜青",
            wallpaper = listOf(Color(0xFF0B2B2A), Color(0xFF0B0F14), Color(0xFF1A2038)),
            wallpaperLight = listOf(Color(0xFFDDF5EE), Color(0xFFF5F7F9), Color(0xFFE3ECFF)),
            light = inkLight, dark = inkDark,
            terminalLight = "light", terminalDark = "midnight",
        ),
        AppThemeSpec(
            id = "fresh26", label = "26清新",
            wallpaper = listOf(Color(0xFF12203A), Color(0xFF1C1630), Color(0xFF0B1220)),
            wallpaperLight = listOf(Color(0xFF8FC7FF), Color(0xFFF0D3F7), Color(0xFFFFF3FA)),
            light = freshLight, dark = freshDark,
            terminalLight = "light", terminalDark = "dracula",
        ),
        AppThemeSpec(
            id = "liquid", label = "液态夜",
            wallpaper = listOf(Color(0xFF04140F), Color(0xFF0A1F2E), Color(0xFF071018)),
            light = liquidDark, dark = liquidDark, darkOnly = true,
            terminalLight = "midnight", terminalDark = "midnight",
        ),
        AppThemeSpec(
            id = "sakura", label = "樱花",
            wallpaper = listOf(Color(0xFF2A0E1E), Color(0xFF1A0A14), Color(0xFF24102A)),
            wallpaperLight = listOf(Color(0xFFFFD3E8), Color(0xFFFFF4FB), Color(0xFFEAD9FF)),
            light = sakuraLight, dark = sakuraDark,
            terminalLight = "light", terminalDark = "dracula",
        ),
        AppThemeSpec(
            id = "deepsea", label = "深海",
            wallpaper = listOf(Color(0xFF07142E), Color(0xFF1B2450), Color(0xFF0B1A3A)),
            light = deepDark, dark = deepDark, darkOnly = true,
            terminalLight = "midnight", terminalDark = "midnight",
        ),
        AppThemeSpec(
            id = "plain", label = "纯净",
            wallpaper = emptyList(),
            light = inkLight, dark = plainDark, glass = false,
            terminalLight = "light", terminalDark = "midnight",
        ),
    )

    const val DEFAULT_ID = "ink"

    fun byId(id: String?): AppThemeSpec = all.firstOrNull { it.id == id } ?: all.first()

    /** Terminal theme paired with the app theme (for "terminal follows app theme"). */
    fun pairedTerminal(spec: AppThemeSpec, dark: Boolean): String =
        if (dark) spec.terminalDark else spec.terminalLight
}
