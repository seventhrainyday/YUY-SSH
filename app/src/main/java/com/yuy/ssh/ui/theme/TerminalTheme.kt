package com.yuy.ssh.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** A terminal color scheme: background, foreground, 16 ANSI colours, cursor + selection. */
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
    /** Provenance of the palette (official colour sheet / repo). */
    val source: String = "官方色板",
)

/** Built-in terminal color themes (separate from the app theme). */
object TerminalThemes {
    private fun c(v: Long) = Color(v)
    private fun ansi(vararg v: Long): List<Color> = v.map { Color(it) }

    val all: List<TerminalTheme> = listOf(
        TerminalTheme(
            id = "midnight", label = "Midnight",
            background = c(0xFF0B0F14), foreground = c(0xFFE6EDF3), cursor = c(0xFFE6EDF3),
            ansi = ansi(
                0xFF0B0F14, 0xFFFF6B6B, 0xFF35C4A0, 0xFFE0C069,
                0xFF5B9DFF, 0xFFC586C0, 0xFF56B6C2, 0xFFE6EDF3,
                0xFF5B6875, 0xFFFF8B8B, 0xFF5BE0B8, 0xFFF0D27A,
                0xFF7FB4FF, 0xFFD9A6D3, 0xFF7ED6E0, 0xFFFFFFFF,
            ),
            source = "YUY-SSH 自带",
        ),
        TerminalTheme(
            id = "solarized_dark", label = "Solarized Dark",
            background = c(0xFF002B36), foreground = c(0xFF839496), cursor = c(0xFF93A1A1),
            ansi = ansi(
                0xFF073642, 0xFFDC322F, 0xFF859900, 0xFFB58900,
                0xFF268BD2, 0xFFD33682, 0xFF2AA198, 0xFFEEE8D5,
                0xFF002B36, 0xFFCB4B16, 0xFF586E75, 0xFF657B83,
                0xFF839496, 0xFF6C71C4, 0xFF93A1A1, 0xFFFDF6E3,
            ),
            source = "Solarized (ethanschoonover.com/solarized)",
        ),
        TerminalTheme(
            id = "dracula", label = "Dracula",
            background = c(0xFF282A36), foreground = c(0xFFF8F8F2), cursor = c(0xFFF8F8F2),
            ansi = ansi(
                0xFF21222C, 0xFFFF5555, 0xFF50FA7B, 0xFFF1FA8C,
                0xFFBD93F9, 0xFFFF79C6, 0xFF8BE9FD, 0xFFF8F8F2,
                0xFF6272A4, 0xFFFF6E6E, 0xFF69FF94, 0xFFFFFFA5,
                0xFFD6ACFF, 0xFFFF92DF, 0xFFA4FFFF, 0xFFFFFFFF,
            ),
            source = "Dracula (draculatheme.com)",
        ),
        TerminalTheme(
            id = "gruvbox", label = "Gruvbox Dark",
            background = c(0xFF282828), foreground = c(0xFFEBDBB2), cursor = c(0xFFEBDBB2),
            ansi = ansi(
                0xFF282828, 0xFFCC241D, 0xFF98971A, 0xFFD79921,
                0xFF458588, 0xFFB16286, 0xFF689D6A, 0xFFA89984,
                0xFF928374, 0xFFFB4934, 0xFFB8BB26, 0xFFFABD2F,
                0xFF83A598, 0xFFD3869B, 0xFF8EC07C, 0xFFEBDBB2,
            ),
            source = "Gruvbox (morhetz/gruvbox)",
        ),
        TerminalTheme(
            id = "light", label = "Light",
            background = c(0xFFF6F8FA), foreground = c(0xFF24292F), cursor = c(0xFF24292F),
            ansi = ansi(
                0xFF24292F, 0xFFCF222E, 0xFF116329, 0xFF4D2D00,
                0xFF0969DA, 0xFF8250DF, 0xFF1B7C83, 0xFF6E7781,
                0xFF57606A, 0xFFA40E26, 0xFF1A7F37, 0xFF633C01,
                0xFF218BFF, 0xFFA475F9, 0xFF3192AA, 0xFF8C959F,
            ),
            source = "GitHub Light (primer/primitives)",
        ),
        TerminalTheme(
            id = "tokyo_night", label = "Tokyo Night",
            background = c(0xFF1A1B26), foreground = c(0xFFC0CAF5), cursor = c(0xFFC0CAF5),
            ansi = ansi(
                0xFF15161E, 0xFFF7768E, 0xFF9ECE6A, 0xFFE0AF68,
                0xFF7AA2F7, 0xFFBB9AF7, 0xFF7DCFFF, 0xFFA9B1D6,
                0xFF414868, 0xFFF7768E, 0xFF9ECE6A, 0xFFE0AF68,
                0xFF7AA2F7, 0xFFBB9AF7, 0xFF7DCFFF, 0xFFC0CAF5,
            ),
            source = "Tokyo Night (enkia/tokyo-night-vscode-theme)",
        ),
        TerminalTheme(
            id = "catppuccin_mocha", label = "Catppuccin Mocha",
            background = c(0xFF1E1E2E), foreground = c(0xFFCDD6F4), cursor = c(0xFFF5E0DC),
            ansi = ansi(
                0xFF45475A, 0xFFF38BA8, 0xFFA6E3A1, 0xFFF9E2AF,
                0xFF89B4FA, 0xFFF5C2E7, 0xFF94E2D5, 0xFFBAC2DE,
                0xFF585B70, 0xFFF38BA8, 0xFFA6E3A1, 0xFFF9E2AF,
                0xFF89B4FA, 0xFFF5C2E7, 0xFF94E2D5, 0xFFA6ADC8,
            ),
            source = "Catppuccin (catppuccin/catppuccin)",
        ),
        TerminalTheme(
            id = "catppuccin_latte", label = "Catppuccin Latte",
            background = c(0xFFEFF1F5), foreground = c(0xFF4C4F69), cursor = c(0xFFDC8A78),
            ansi = ansi(
                0xFF5C5F77, 0xFFD20F39, 0xFF40A02B, 0xFFDF8E1D,
                0xFF1E66F5, 0xFFEA76CB, 0xFF179299, 0xFFACB0BE,
                0xFF6C6F85, 0xFFD20F39, 0xFF40A02B, 0xFFDF8E1D,
                0xFF1E66F5, 0xFFEA76CB, 0xFF179299, 0xFFBCC0CC,
            ),
            source = "Catppuccin (catppuccin/catppuccin)",
        ),
        TerminalTheme(
            id = "nord", label = "Nord",
            background = c(0xFF2E3440), foreground = c(0xFFD8DEE9), cursor = c(0xFFD8DEE9),
            ansi = ansi(
                0xFF3B4252, 0xFFBF616A, 0xFFA3BE8C, 0xFFEBCB8B,
                0xFF81A1C1, 0xFFB48EAD, 0xFF88C0D0, 0xFFE5E9F0,
                0xFF4C566A, 0xFFBF616A, 0xFFA3BE8C, 0xFFEBCB8B,
                0xFF81A1C1, 0xFFB48EAD, 0xFF8FBCBB, 0xFFECEFF4,
            ),
            source = "Nord (nordtheme.com)",
        ),
        TerminalTheme(
            id = "one_dark", label = "One Dark",
            background = c(0xFF282C34), foreground = c(0xFFABB2BF), cursor = c(0xFF528BFF),
            ansi = ansi(
                0xFF282C34, 0xFFE06C75, 0xFF98C379, 0xFFE5C07B,
                0xFF61AFEF, 0xFFC678DD, 0xFF56B6C2, 0xFFABB2BF,
                0xFF5C6370, 0xFFE06C75, 0xFF98C379, 0xFFE5C07B,
                0xFF61AFEF, 0xFFC678DD, 0xFF56B6C2, 0xFFFFFFFF,
            ),
            source = "One Dark (atom/one-dark-syntax)",
        ),
        TerminalTheme(
            id = "monokai", label = "Monokai",
            background = c(0xFF272822), foreground = c(0xFFF8F8F2), cursor = c(0xFFF8F8F0),
            ansi = ansi(
                0xFF272822, 0xFFF92672, 0xFFA6E22E, 0xFFF4BF75,
                0xFF66D9EF, 0xFFAE81FF, 0xFFA1EFE4, 0xFFF8F8F2,
                0xFF75715E, 0xFFF92672, 0xFFA6E22E, 0xFFF4BF75,
                0xFF66D9EF, 0xFFAE81FF, 0xFFA1EFE4, 0xFFF9F8F5,
            ),
            source = "Monokai (sublime-monokai)",
        ),
        TerminalTheme(
            id = "rose_pine", label = "Rose Pine",
            background = c(0xFF191724), foreground = c(0xFFE0DEF4), cursor = c(0xFF524F67),
            ansi = ansi(
                0xFF26233A, 0xFFEB6F92, 0xFF31748F, 0xFFF6C177,
                0xFF9CCFD8, 0xFFC4A7E7, 0xFFEBBCBA, 0xFFE0DEF4,
                0xFF6E6A86, 0xFFEB6F92, 0xFF31748F, 0xFFF6C177,
                0xFF9CCFD8, 0xFFC4A7E7, 0xFFEBBCBA, 0xFFE0DEF4,
            ),
            source = "Rose Pine (rosepinetheme.com)",
        ),
        TerminalTheme(
            id = "kanagawa", label = "Kanagawa",
            background = c(0xFF1F1F28), foreground = c(0xFFDCD7BA), cursor = c(0xFFC8C093),
            ansi = ansi(
                0xFF090618, 0xFFC34043, 0xFF76946A, 0xFFC0A36E,
                0xFF7E9CD8, 0xFF957FB8, 0xFF6A9589, 0xFFDCD7BA,
                0xFF727169, 0xFFE82424, 0xFF98BB6C, 0xFFE6C384,
                0xFF7FB4CA, 0xFF938AA9, 0xFF7AA89F, 0xFFC8C093,
            ),
            source = "Kanagawa (rebelot/kanagawa.nvim)",
        ),
        TerminalTheme(
            id = "everforest", label = "Everforest",
            background = c(0xFF2D353B), foreground = c(0xFFD3C6AA), cursor = c(0xFFD3C6AA),
            ansi = ansi(
                0xFF475258, 0xFFE67E80, 0xFFA7C080, 0xFFDBBC7F,
                0xFF7FBBB3, 0xFFD699B6, 0xFF83C092, 0xFFD3C6AA,
                0xFF475258, 0xFFE67E80, 0xFFA7C080, 0xFFDBBC7F,
                0xFF7FBBB3, 0xFFD699B6, 0xFF83C092, 0xFFD3C6AA,
            ),
            source = "Everforest (sainnhe/everforest)",
        ),
        TerminalTheme(
            id = "solarized_light", label = "Solarized Light",
            background = c(0xFFFDF6E3), foreground = c(0xFF657B83), cursor = c(0xFF586E75),
            ansi = ansi(
                0xFF073642, 0xFFDC322F, 0xFF859900, 0xFFB58900,
                0xFF268BD2, 0xFFD33682, 0xFF2AA198, 0xFFEEE8D5,
                0xFF002B36, 0xFFCB4B16, 0xFF586E75, 0xFF657B83,
                0xFF839496, 0xFF6C71C4, 0xFF93A1A1, 0xFFFDF6E3,
            ),
            source = "Solarized (ethanschoonover.com/solarized)",
        ),
    )

    const val DEFAULT_ID = "midnight"

    fun byId(id: String?): TerminalTheme = all.firstOrNull { it.id == id } ?: all.first()

    fun ansiArgb(theme: TerminalTheme): IntArray = theme.ansi.map { it.toArgb() }.toIntArray()

    fun contrastRatio(a: Color, b: Color): Double {
        fun lum(c: Color): Double {
            fun f(v: Float): Double {
                val d = v.toDouble()
                return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
        }
        val la = lum(a); val lb = lum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** WCAG contrast ratio of the theme's body text on its background. */
    fun bodyContrast(theme: TerminalTheme): Double = contrastRatio(theme.foreground, theme.background)

    /** Themes whose official palette's body contrast is below 4.5:1 (annotated in the picker). */
    val lowContrastIds: Set<String> get() = all.filter { bodyContrast(it) < 4.5 }.map { it.id }.toSet()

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
