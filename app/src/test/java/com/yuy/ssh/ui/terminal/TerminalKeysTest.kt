package com.yuy.ssh.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.13：键盘栏重做 —— 默认两行大键、序列、附加键目录与顺序规则。 */
class TerminalKeysTest {

    @Test
    fun default_two_row_layout_matches_spec() {
        assertEquals(listOf("命令", "ESC", "TAB", "↑", "HOME", "END"), TerminalKeys.ROW1.map { it.label })
        assertEquals(listOf("CTRL", "CTRL+C", "←", "↓", "→", "输入"), TerminalKeys.ROW2.map { it.label })
        val byLabel = (TerminalKeys.ROW1 + TerminalKeys.ROW2).associateBy { it.label }
        assertEquals("\u001b", byLabel["ESC"]!!.seq)
        assertEquals("\t", byLabel["TAB"]!!.seq)
        assertEquals("\u001b[A", byLabel["↑"]!!.seq)
        assertEquals("\u001b[H", byLabel["HOME"]!!.seq)
        assertEquals("\u001b[F", byLabel["END"]!!.seq)
        assertEquals("\u0003", byLabel["CTRL+C"]!!.seq)
        assertEquals("\u001b[D", byLabel["←"]!!.seq)
        assertEquals("\u001b[B", byLabel["↓"]!!.seq)
        assertEquals("\u001b[C", byLabel["→"]!!.seq)
        assertEquals(TerminalKeys.ACTION_SNIPPETS, byLabel["命令"]!!.action)
        assertEquals(TerminalKeys.ACTION_IME, byLabel["输入"]!!.action)
        assertEquals(TerminalKeys.ACTION_CTRL, byLabel["CTRL"]!!.action)
    }

    @Test
    fun extra_catalog_has_alt_paging_symbols_and_f1_to_f12() {
        val labels = TerminalKeys.EXTRA_CATALOG.map { it.label }
        for (l in listOf("ALT", "PgUp", "PgDn", "|", "~", "/", "-", "_", ":", "*")) assertTrue(l in labels)
        for (i in 1..12) assertTrue("F$i" in labels)
        val by = TerminalKeys.EXTRA_CATALOG.associateBy { it.label }
        assertEquals(TerminalKeys.ACTION_ALT, by["ALT"]!!.action)
        assertEquals("\u001b[5~", by["PgUp"]!!.seq)
        assertEquals("\u001b[6~", by["PgDn"]!!.seq)
        assertEquals("\u001bOP", by["F1"]!!.seq)
        assertEquals("\u001bOS", by["F4"]!!.seq)
        assertEquals("\u001b[15~", by["F5"]!!.seq)
        assertEquals("\u001b[24~", by["F12"]!!.seq)
    }

    @Test
    fun normalize_and_extras_keep_order_and_drop_unknown() {
        assertEquals(listOf("F1", "ALT", "PgUp"), TerminalKeys.normalize(listOf("F1", "Bogus", "ALT", "F1", "PgUp")))
        assertEquals(listOf("ALT", "F5"), TerminalKeys.extras(listOf("ALT", "nope", "F5")).map { it.label })
        assertTrue(TerminalKeys.extras(emptyList()).isEmpty())
    }

    @Test
    fun single_row_starts_with_command_ctrl_and_ends_with_input() {
        val keys = TerminalKeys.singleRowKeys(listOf("ALT", "F1"))
        assertEquals("命令", keys.first().label)
        assertEquals("CTRL", keys[1].label)
        assertEquals("输入", keys.last().label)
        val labels = keys.map { it.label }
        assertTrue(labels.indexOf("ALT") < labels.indexOf("F1"))
        assertEquals("↑", labels[labels.indexOf("↑")])
    }
}
