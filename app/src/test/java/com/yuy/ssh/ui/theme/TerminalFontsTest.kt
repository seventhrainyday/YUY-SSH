package com.yuy.ssh.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalFontsTest {
    @Test
    fun bundled_fonts_are_listed_with_ids_and_licenses() {
        val ids = TerminalFonts.all.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(ids.contains("system"))
        // 3 bundled open-source fonts (+ system fallback)
        assertEquals(4, TerminalFonts.all.size)
        assertTrue(TerminalFonts.all.filter { it.id != "system" }.all { it.license == "OFL-1.1" })
        assertEquals("系统等宽", TerminalFonts.labelFor("nope"))
        assertEquals("已导入字体", TerminalFonts.labelFor(TerminalFonts.IMPORTED_ID))
    }

    @Test
    fun terminal_theme_catalogue_has_15_themes_and_contrast_audit() {
        assertEquals(15, TerminalThemes.all.size)
        assertEquals(setOf("solarized_light"), TerminalThemes.lowContrastIds)
        assertTrue(TerminalThemes.all.all { it.source.isNotBlank() })
    }
}
