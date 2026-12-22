package com.yuy.ssh.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** A terminal color scheme: background, foreground and 16 ANSI colors. */
data class TerminalTheme(
    val id: String,
    val label: String,
    val background: Color,
    val foreground: Color,
    val ansi: List<Color>,
    /** Cursor colour (drawn as a solid block instead of the pixel-inverting cursor). */
    val cursor: Color = foreground,
    /** Selection background (alpha blended over the terminal background). */
    val selection: Color = foreground.copy(alpha = 0.32f),
)

/** Built-in terminal color themes (separate from the app theme). */
object TerminalThemes {
    private fun c(v: Long) = Color(v)

    val all: List<TerminalTheme> = listOf(
        TerminalTheme(
            id = "midnight", label = "Midnight",
            background = c(0xFF0B0F14), foreground = c(0xFFE6EDF3), cursor = c(0xFFE6EDF3),
            ansi = listOf(
                c(0xFF0B0F14), c(0xFFFF6B6B), c(0xFF35C4A0), c(0xFFE0C069),
                c(0xFF5B9DFF), c(0xFFC586C0), c(0xFF56B6C2), c(0xFFE6EDF3),
                c(0xFF5B6875), c(0xFFFF8B8B), c(0xFF5BE0B8), c(0xFFF0D27A),
                c(0xFF7FB4FF), c(0xFFD9A6D3), c(0xFF7ED6E0), c(0xFFFFFFFF),
            ),
        ),
        TerminalTheme(
            id = "solarized_dark", label = "Solarized Dark",
            background = c(0xFF002B36), foreground = c(0xFF839496), cursor = c(0xFF93A1A1),
            ansi = listOf(
                c(0xFF073642), c(0xFFDC322F), c(0xFF859900), c(0xFFB58900),
                c(0xFF268BD2), c(0xFFD33682), c(0xFF2AA198), c(0xFFEEE8D5),
                c(0xFF002B36), c(0xFFCB4B16), c(0xFF586E75), c(0xFF657B83),
                c(0xFF839496), c(0xFF6C71C4), c(0xFF93A1A1), c(0xFFFDF6E3),
            ),
        ),
        TerminalTheme(
            id = "dracula", label = "Dracula",
            background = c(0xFF282A36), foreground = c(0xFFF8F8F2), cursor = c(0xFFF8F8F2),
            ansi = listOf(
                c(0xFF21222C), c(0xFFFF5555), c(0xFF50FA7B), c(0xFFF1FA8C),
                c(0xFFBD93F9), c(0xFFFF79C6), c(0xFF8BE9FD), c(0xFFF8F8F2),
                c(0xFF6272A4), c(0xFFFF6E6E), c(0xFF69FF94), c(0xFFFFFFA5),
                c(0xFFD6ACFF), c(0xFFFF92DF), c(0xFFA4FFFF), c(0xFFFFFFFF),
            ),
        ),
        TerminalTheme(
            id = "gruvbox", label = "Gruvbox Dark",
            background = c(0xFF282828), foreground = c(0xFFEBDBB2), cursor = c(0xFFEBDBB2),
            ansi = listOf(
                c(0xFF282828), c(0xFFCC241D), c(0xFF98971A), c(0xFFD79921),
                c(0xFF458588), c(0xFFB16286), c(0xFF689D6A), c(0xFFA89984),
                c(0xFF928374), c(0xFFFB4934), c(0xFFB8BB26), c(0xFFFABD2F),
                c(0xFF83A598), c(0xFFD3869B), c(0xFF8EC07C), c(0xFFEBDBB2),
            ),
        ),
        TerminalTheme(
            id = "light", label = "Light",
            background = c(0xFFF6F8FA), foreground = c(0xFF24292F), cursor = c(0xFF24292F),
            ansi = listOf(
                c(0xFF24292F), c(0xFFCF222E), c(0xFF116329), c(0xFF4D2D00),
                c(0xFF0969DA), c(0xFF8250DF), c(0xFF1B7C83), c(0xFF6E7781),
                c(0xFF57606A), c(0xFFA40E26), c(0xFF1A7F37), c(0xFF633C01),
                c(0xFF218BFF), c(0xFFA475F9), c(0xFF3192AA), c(0xFF8C959F),
            ),
        ),
    )

    const val DEFAULT_ID = "midnight"

    fun byId(id: String?): TerminalTheme = all.firstOrNull { it.id == id } ?: all.first()

    fun ansiArgb(theme: TerminalTheme): IntArray = theme.ansi.map { it.toArgb() }.toIntArray()

    /**
     * Applies the FULL scheme (ANSI palette + default fg/bg) to an emulator.
     * Previously only the ANSI palette was set, so normal output kept the old default
     * colours and switching themes looked like it did nothing.
     */
    fun applyTo(emulator: org.connectbot.terminal.TerminalEmulator, theme: TerminalTheme) {
        emulator.applyColorScheme(
            ansiColors = ansiArgb(theme),
            defaultForeground = theme.foreground.toArgb(),
            defaultBackground = theme.background.toArgb(),
        )
    }
}
