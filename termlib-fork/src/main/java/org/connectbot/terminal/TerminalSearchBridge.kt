package org.connectbot.terminal

/**
 * Fork addition: a tiny public bridge over the internal TerminalScreenState so the
 * host app can search terminal text and scroll to a match without exposing the
 * internal snapshot/line types.
 */
interface TerminalSearchBridge {
    /** All retained lines (scrollback + current screen), oldest first. */
    fun lineTexts(): List<String>

    /**
     * Per-line soft-wrap flags matching [lineTexts] order: `true` when that physical line
     * wrapped into the next one (no hard newline). Empty list = unknown (fall back to the
     * column-width heuristic in TerminalCopyTools.joinWrappedLines).
     */
    fun lineWraps(): List<Boolean> = emptyList()

    /** Number of scrollback (history) lines above the visible screen. */
    val scrollbackSize: Int

    /** Visible screen width in columns. */
    val cols: Int

    /** Visible screen height in rows. */
    val rows: Int

    /** Current scroll position: 0 = bottom (live screen), >0 = scrolled back. */
    val scrollbackPosition: Int

    /** Scroll by a relative delta (positive = up/back, negative = down/forward). */
    fun scrollBy(delta: Int)
}
