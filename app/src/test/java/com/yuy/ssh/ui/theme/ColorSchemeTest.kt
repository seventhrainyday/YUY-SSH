package com.yuy.ssh.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 4D: no Material default purple may leak through in either scheme. */
class ColorSchemeTest {

    @Test
    fun light_scheme_overrides_secondary_and_tertiary_roles() {
        val s = lightColorsForTest()
        assertNotEquals("secondaryContainer still default M3 purple", Color(0xFFE8DEF8), s.secondaryContainer)
        assertNotEquals("tertiary still default M3", Color(0xFF7D5260), s.tertiary)
        assertNotEquals("surfaceContainerHighest default", Color(0xFFE6E0E9), s.surfaceContainerHighest)
        assertNotEquals("onSecondaryContainer default", Color(0xFF1D192B), s.onSecondaryContainer)
    }

    @Test
    fun dark_scheme_sets_containers_and_tertiary() {
        val s = darkColorsForTest()
        assertNotEquals("secondaryContainer default dark", Color(0xFF332D41), s.secondaryContainer)
        assertNotEquals("surfaceContainerHighest default dark", Color(0xFF36343B), s.surfaceContainerHighest)
        assertNotEquals("tertiary unspecified", Color.Unspecified, s.tertiary)
    }
}
