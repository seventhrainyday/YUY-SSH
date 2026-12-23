package com.yuy.ssh.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Test

/**
 * P0: per-theme contrast self-check. Body text >= 4.5:1, large/accent >= 3:1.
 * Prints a markdown result table (captured in test output) and fails if a role is under target.
 */
class AppThemeContrastTest {

    private fun lum(c: Color): Double {
        fun f(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
    }

    private fun ratio(a: Color, b: Color): Double {
        val la = lum(a); val lb = lum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private data class Pair(val label: String, val fg: Color, val bg: Color, val min: Double)

    private fun checks(s: ColorScheme): List<Pair> = listOf(
        Pair("onBackground/background", s.onBackground, s.background, 4.5),
        Pair("onSurface/surface", s.onSurface, s.surface, 4.5),
        Pair("onSurfaceVariant/surface", s.onSurfaceVariant, s.surface, 4.5),
        Pair("onPrimary/primary", s.onPrimary, s.primary, 4.5),
        Pair("onPrimaryContainer/primaryContainer", s.onPrimaryContainer, s.primaryContainer, 4.5),
        Pair("onSecondaryContainer/secondaryContainer", s.onSecondaryContainer, s.secondaryContainer, 4.5),
        Pair("primary/background (accent)", s.primary, s.background, 3.0),
        Pair("error/surface", s.error, s.surface, 3.0),
    )

    @Test
    fun all_theme_roles_meet_contrast_targets() {
        val sb = StringBuilder()
        sb.appendLine("| 主题 | 版本 | onBackground | onSurface | onSurfaceVariant | onPrimary | onPrimaryContainer | onSecContainer | primary(accent) | error |")
        sb.appendLine("|---|---|---|---|---|---|---|---|---|---|")
        val failures = mutableListOf<String>()
        for (t in AppThemes.all) {
            val variants = if (t.darkOnly) listOf("dark" to t.dark)
            else listOf("light" to t.light, "dark" to t.dark)
            for ((name, scheme) in variants) {
                val cs = checks(scheme)
                sb.appendLine("| ${t.label} | $name | " + cs.joinToString(" | ") { "%.2f".format(it.let { p -> ratio(p.fg, p.bg) }) } + " |")
                for (p in cs) {
                    val r = ratio(p.fg, p.bg)
                    if (r < p.min) failures += "${t.id}/$name ${p.label}: %.2f < %.1f".format(r, p.min)
                }
            }
        }
        println(sb.toString())
        org.junit.Assert.assertTrue("contrast failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
