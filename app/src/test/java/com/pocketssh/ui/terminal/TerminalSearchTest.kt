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
}
