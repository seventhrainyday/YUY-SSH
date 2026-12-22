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
}
