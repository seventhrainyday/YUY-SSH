package com.yuy.ssh.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.13.1 回归契约：长按终端必须进入选区模式（双手柄 + 放大镜 + 边缘自动滚动），
 * 不允许再被「长按直接弹菜单」拦截；选区工具栏 = 复制/全选/分享/菜单，菜单展开 5 项。
 *
 * 说明：termlib 的 `Terminal` 组合函数依赖 JNI（jni_cb_term），Robolectric JVM 里跑不了真手势，
 * 所以这里既测工具栏纯模型，也直接对 termlib 源码做契约断言（防止长按拦截逻辑回归）。
 * 真机/Redroid 的手柄+放大镜+工具栏截图见 docs/DEVICE-ACCEPTANCE §23。
 */
class LongPressSelectionRegressionTest {

    @Test
    fun selection_toolbar_has_four_actions_and_five_menu_items() {
        assertEquals(listOf("复制", "全选", "分享", "菜单"), SelectionToolbarModel.actions)
        assertEquals(
            listOf("复制整个会话（选择文本）", "复制全部会话", "粘贴", "保存副本", "保持屏幕常亮", "清除"),
            SelectionToolbarModel.menuActions,
        )
        assertEquals("保持屏幕常亮：开", SelectionToolbarModel.keepScreenOnLabel(false))
        assertEquals("保持屏幕常亮：关", SelectionToolbarModel.keepScreenOnLabel(true))
    }

    private fun source(relative: String): String {
        val candidates = listOf(File(relative), File("../$relative"), File("../../$relative"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("source not found: $relative (cwd=${File(".").absolutePath})")
    }

    @Test
    fun termlib_long_press_starts_selection_with_magnifier_and_autoscroll() {
        val src = source("termlib-fork/src/main/java/org/connectbot/terminal/Terminal.kt")
        // 不允许再有「长按菜单拦截」入口
        assertFalse("Terminal.kt must not intercept long press with a menu", src.contains("onLongPressMenu"))
        val start = src.indexOf("longPressDetected = true")
        assertTrue("long press block missing", start >= 0)
        val end = src.indexOf("// 3. Setup tracking", start)
        val block = src.substring(start, if (end > start) end else minOf(src.length, start + 3000))
        assertTrue("long press must enter selection gesture", block.contains("gestureType = GestureType.Selection"))
        assertTrue("long press must start selection", block.contains("selectionManager.startSelection("))
        assertTrue("long press must show magnifier", block.contains("showMagnifier = true"))
        assertTrue("long press must wire edge auto-scroll", block.contains("startAutoScroll()"))
        assertTrue("long press must wire onAutoScroll", block.contains("onAutoScroll ="))
    }

    @Test
    fun double_tap_word_and_triple_tap_line_paths_still_exist() {
        val src = source("termlib-fork/src/main/java/org/connectbot/terminal/Terminal.kt")
        assertTrue("double-tap word selection missing", src.contains("SelectionMode.WORD"))
        assertTrue("triple-tap line selection missing", src.contains("SelectionMode.LINE"))
    }

    @Test
    fun terminal_screen_has_no_long_press_menu_dialog_and_renders_selection_toolbar() {
        val src = source("app/src/main/java/com/yuy/ssh/ui/terminal/TerminalScreen.kt")
        assertFalse("TerminalScreen must not pass onLongPressMenu", src.contains("onLongPressMenu"))
        assertFalse("longPressMenu dialog state must be gone", src.contains("var longPressMenu"))
        assertTrue("selection toolbar must use the shared model", src.contains("SelectionToolbarModel.actions"))
        assertTrue("selection toolbar menu must use the shared model", src.contains("SelectionToolbarModel.menuActions"))
        assertTrue("selection copy must use selectedText()", src.contains("selectedText()"))
        assertTrue("selection toolbar must have 全选", src.contains("selectAll()"))
    }

    @Test
    fun all_copy_paths_pass_soft_wrap_flags() {
        val src = source("app/src/main/java/com/yuy/ssh/ui/terminal/TerminalScreen.kt")
        assertTrue(src.contains("b.lineWraps().takeLast(b.rows)"))
        assertTrue(src.contains("b.lineTexts(), b.cols, smartJoin, b.lineWraps()"))
        assertTrue(src.contains("it.lineTexts(), it.cols, smartJoin, it.lineWraps()"))
    }

    @Test
    fun overflow_menu_has_direct_copy_all_and_select_text_entry_below_it() {
        val src = source("app/src/main/java/com/yuy/ssh/ui/terminal/TerminalScreen.kt")
        val iAll = src.indexOf("Text(\"复制全部会话\")")
        val iSel = src.indexOf("Text(\"复制整个会话（选择文本）\")")
        assertTrue("⋮ menu must have 复制全部会话", iAll >= 0)
        assertTrue("⋮ menu must have 复制整个会话（选择文本）", iSel >= 0)
        assertTrue("选择文本 entry must come right after 复制全部会话", iSel > iAll && iSel - iAll < 300)
        // 菜单里不再出现英文 scrollback 文案
        assertFalse("menu label must not contain English scrollback", src.contains("复制全部 scrollback"))
        assertFalse(src.contains("已复制全部 scrollback"))
        // 点该项打开原选择文本页
        val block = src.substring(iSel, iSel + 200)
        assertTrue(block.contains("sessionTextOpen = true"))
    }

    @Test
    fun selection_toolbar_menu_and_termlib_menu_have_the_select_text_entry() {
        val toolbar = source("app/src/main/java/com/yuy/ssh/ui/terminal/SelectionToolbarModel.kt")
        assertTrue(toolbar.contains("复制整个会话（选择文本）"))
        assertTrue(toolbar.contains("复制全部会话"))
        val term = source("termlib-fork/src/main/java/org/connectbot/terminal/Terminal.kt")
        assertTrue(term.contains("复制整个会话（选择文本）"))
        assertTrue(term.contains("复制全部会话"))
        assertFalse(term.contains("复制全部 scrollback"))
        assertTrue(term.contains("onSessionTextRequested"))
        val screen = source("app/src/main/java/com/yuy/ssh/ui/terminal/TerminalScreen.kt")
        assertTrue(screen.contains("onSessionTextRequested = { sessionTextOpen = true }"))
        // 选择文本页仍走 1.13.1 折行规则（带 lineWraps）
        assertTrue(screen.contains("it.lineTexts(), it.cols, smartJoin, it.lineWraps()"))
    }
}
