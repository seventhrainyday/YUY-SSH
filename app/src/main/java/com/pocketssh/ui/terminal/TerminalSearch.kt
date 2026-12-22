package com.pocketssh.ui.terminal

/** One match of a search query inside a terminal text snapshot. */
data class TerminalMatch(
    val lineNumber: Int,
    val column: Int,
    val lineText: String,
)

/** Pure, unit-testable search over a plain-text terminal dump. */
object TerminalSearch {

    fun findMatches(text: String, query: String, ignoreCase: Boolean = true): List<TerminalMatch> {
        if (query.isEmpty()) return emptyList()
        val out = ArrayList<TerminalMatch>()
        text.split('\n').forEachIndexed { idx, raw ->
            val line = raw.trimEnd()
            var from = 0
            while (from <= line.length) {
                val col = line.indexOf(query, from, ignoreCase)
                if (col < 0) break
                out.add(TerminalMatch(lineNumber = idx + 1, column = col, lineText = line))
                from = col + maxOf(1, query.length)
            }
        }
        return out
    }

    fun countLinesWithMatches(matches: List<TerminalMatch>): Int =
        matches.map { it.lineNumber }.distinct().size

    /**
     * Delta to pass to scrollBy so that [absLine] (0 = oldest scrollback line) ends up
     * roughly centered in a viewport of [rows] lines.
     */
    fun scrollDeltaFor(scrollbackSize: Int, rows: Int, currentPosition: Int, absLine: Int): Int {
        if (rows <= 0) return 0
        val top = (absLine - rows / 2).coerceIn(0, scrollbackSize)
        val desired = scrollbackSize - top
        return desired - currentPosition
    }
}
