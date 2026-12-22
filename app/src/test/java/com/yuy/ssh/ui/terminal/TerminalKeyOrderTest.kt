package com.yuy.ssh.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalKeyOrderTest {
    private val defaults = listOf("Esc", "Tab", "↑", "↓", "←", "→")

    @Test
    fun empty_custom_uses_default_order() {
        assertEquals(defaults, TerminalKeyOrder.reorder(defaults, emptyList()))
    }

    @Test
    fun custom_order_applied_and_unknown_dropped_rest_appended() {
        val custom = listOf("→", "Esc", "BOGUS")
        assertEquals(listOf("→", "Esc", "Tab", "↑", "↓", "←"), TerminalKeyOrder.reorder(defaults, custom))
    }

    @Test
    fun missing_default_keys_are_appended_in_default_order() {
        assertEquals(listOf("Tab", "Esc", "↑", "↓", "←", "→"), TerminalKeyOrder.reorder(defaults, listOf("Tab")))
    }
}
