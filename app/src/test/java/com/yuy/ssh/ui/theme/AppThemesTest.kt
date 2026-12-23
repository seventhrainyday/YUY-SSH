package com.yuy.ssh.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemesTest {

    private fun luminance(c: Color): Double {
        fun f(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun all_themes_have_distinct_ids_complete_schemes_and_no_default_purple() {
        val ids = AppThemes.all.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(AppThemes.all.size >= 5)
        for (t in AppThemes.all) {
            // light/dark schemes must not fall back to M3 default purple roles
            assertNotEquals("light secondaryContainer default (${t.id})", Color(0xFFE8DEF8), t.light.secondaryContainer)
            assertNotEquals("dark secondaryContainer default (${t.id})", Color(0xFF332D41), t.dark.secondaryContainer)
            // body text contrast on the solid surfaces
            assertTrue("light onBackground contrast ${t.id}", contrast(t.light.onBackground, t.light.background) >= 4.5)
            assertTrue("dark onSurface contrast ${t.id}", contrast(t.dark.onSurface, t.dark.background) >= 4.5)
            // paired terminal themes exist
            assertTrue(TerminalThemes.all.any { it.id == t.terminalLight })
            assertTrue(TerminalThemes.all.any { it.id == t.terminalDark })
        }
    }

    @Test
    fun glass_themes_have_wallpaper_and_plain_does_not() {
        for (t in AppThemes.all) {
            if (t.id == "plain") {
                assertFalse(t.glass)
                assertTrue(t.wallpaper.isEmpty() && t.wallpaperLight.isEmpty())
            } else {
                assertTrue("${t.id} should have wallpaper", t.wallpaper.size >= 2 && t.wallpaperLight.size >= 2)
                assertTrue("${t.id} should use glass", t.glass)
            }
        }
    }

    @Test
    fun dark_only_themes_exist_and_paired_terminal_resolves() {
        val liquid = AppThemes.byId("liquid")
        assertTrue(liquid.darkOnly)
        val sakura = AppThemes.byId("sakura")
        assertFalse(sakura.darkOnly)
        assertNotEquals(AppThemes.pairedTerminal(sakura, false), AppThemes.pairedTerminal(liquid, true))
        assertEquals("ink", AppThemes.byId("nope").id)
    }
}
