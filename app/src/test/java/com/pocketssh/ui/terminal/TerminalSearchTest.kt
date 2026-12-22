package com.pocketssh.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalSearchTest {

    private val text = """
        boot ok
        ERROR: disk full
        info ERROR again
        all good
    """.trimIndent()

    @Test
    fun finds_all_matches_case_insensitive() {
        val m = TerminalSearch.findMatches(text, "error", ignoreCase = true)
        assertEquals(2, m.size)
        assertEquals(2, m[0].lineNumber)
        assertEquals(0, m[0].column)
        assertEquals(3, m[1].lineNumber)
        assertEquals(2, TerminalSearch.countLinesWithMatches(m))

        val line3 = m[1]
        assertEquals("info ERROR again", line3.lineText)
    }

    @Test
    fun case_sensitive_and_no_match() {
        assertEquals(2, TerminalSearch.findMatches(text, "ERROR", ignoreCase = false).size)
        assertTrue(TerminalSearch.findMatches(text, "zzz").isEmpty())
        assertTrue(TerminalSearch.findMatches(text, "").isEmpty())
    }

    @Test
    fun multiple_matches_on_same_line() {
        val m = TerminalSearch.findMatches("aaaa", "aa")
        assertEquals(2, m.size)
        assertEquals(0, m[0].column)
        assertEquals(2, m[1].column)
    }

    @Test
    fun scroll_delta_centers_target_line() {
        // scrollback 100 lines, viewport 20 rows, currently at bottom (0)
        // target line 50 -> top = (50-10)=40 -> desired position = 100-40 = 60
        assertEquals(60, TerminalSearch.scrollDeltaFor(100, 20, 0, 50))
        // target = oldest line -> top clamped to 0 -> scroll to top (position 100)
        assertEquals(100, TerminalSearch.scrollDeltaFor(100, 20, 0, 0))
        // target at/after the live screen -> top clamped to scrollback -> bottom (position 0)
        assertEquals(0, TerminalSearch.scrollDeltaFor(100, 20, 0, 115))
        // relative: from position 60, target 70 -> top=60 -> desired=40 -> delta=-20
        assertEquals(-20, TerminalSearch.scrollDeltaFor(100, 20, 60, 70))
        // no scrollback -> no movement
        assertEquals(0, TerminalSearch.scrollDeltaFor(0, 20, 0, 0))
        // guard for zero rows
        assertEquals(0, TerminalSearch.scrollDeltaFor(100, 0, 0, 5))
    }
}
