/*
 * YUY-SSH terminal copy helpers.
 *
 * Pure text utilities used by the terminal selection / copy UX:
 *  - word boundary extended to [A-Za-z0-9_./:@-] so paths / IPs / URLs select as one token
 *  - ANSI escape stripping
 *  - wrapped-line joining (a physical line that fills the whole column width is a wrap)
 *  - last-command-output extraction based on prompt lines
 *  - clickable element detection (URL / IPv4 / IPv6 / file path / git hash)
 *
 * These are unit-tested (CopyToolsTest) and have no Android dependencies.
 */
package org.connectbot.terminal

enum class LinkKind { URL, IPV4, IPV6, PATH, GIT_HASH }

data class DetectedLink(
    val start: Int,
    val endExclusive: Int,
    val text: String,
    val kind: LinkKind,
)

object TerminalCopyTools {

    // ---------------------------------------------------------------- word bounds

    private const val WORD_EXTRA = "_./:@-"

    /** Word character class: [A-Za-z0-9_./:@-] (paths / IPs / URLs stay together). */
    fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c in WORD_EXTRA

    /**
     * Word boundary around [col] in [text], following the extended word charset.
     * If the column sits on a non-word gap at the end of the line, snap to the last word
     * (matches the previous selection behaviour).
     */
    fun wordBounds(text: CharSequence, col: Int): IntRange {
        if (text.isEmpty()) return IntRange(0, 0)
        val safe = col.coerceIn(0, text.length - 1)
        if (!isWordChar(text[safe])) {
            val lastWordEnd = text.indices.lastOrNull { isWordChar(text[it]) }
            if (lastWordEnd != null && lastWordEnd < safe) {
                var start = lastWordEnd
                while (start > 0 && isWordChar(text[start - 1])) start--
                return start..lastWordEnd
            }
        }
        val targeting = isWordChar(text[safe])
        var start = safe
        while (start > 0 && isWordChar(text[start - 1]) == targeting) start--
        var end = safe
        while (end < text.length - 1 && isWordChar(text[end + 1]) == targeting) end++
        return start..end
    }

    // ---------------------------------------------------------------- ANSI

    private val ANSI_REGEX = Regex(
        "\u001B(?:\\[[0-9;?]*[ -/]*[@-~]" +          // CSI ... final
            "|\\][^\u0007\u001B]*(?:\u0007|\u001B\\\\)" + // OSC ... BEL/ST
            "|[PX^_][^\u001B]*\u001B\\\\" +          // DCS/SOS/PM/APC
            "|[@-Z\\\\-_])" +                          // 2-byte ESC
            "|\u009B[0-9;?]*[ -/]*[@-~]"              // 8-bit CSI
    )

    /** Remove ANSI/VT escape sequences (CSI, OSC, etc.). Leaves newlines intact. */
    fun stripAnsi(input: String): String = ANSI_REGEX.replace(input, "")

    // ---------------------------------------------------------------- wrapped lines

    /**
     * Join physical lines back into logical lines (1.13.1 strict rule).
     *
     * A line is glued to the next one **only** when it really soft-wrapped:
     *  - when [wraps] (per-line softWrapped flags from the terminal emulator) is supplied,
     *    matches [lines] and contains at least one `true`, only `wraps[i] == true` lines are
     *    glued (authoritative; all-false lists are treated as "flags unavailable");
     *  - otherwise the heuristic is: the line's trimmed content fills the full [cols]
     *    (last column has a non-blank char), it is not a shell prompt line, and the next
     *    line is non-blank and not a prompt line.
     * Blank lines, short lines (including lines padded with trailing spaces to [cols]) and
     * prompt lines always keep their newline. Trailing whitespace per physical line is trimmed.
     */
    fun joinWrappedLines(lines: List<String>, cols: Int, wraps: List<Boolean>? = null): String {
        if (lines.isEmpty()) return ""
        val clean = lines.map { stripAnsi(it).trimEnd() }
        val flags = wraps?.takeIf { it.size == clean.size }
        // 有些构建的 JNI 层不填充 softWrapped（全 false）→ 这时退回列宽启发式；
        // 只有至少有一个 true 时才把 flags 当权威（false 即硬换行）。
        val useFlags = flags != null && flags.any { it }
        val out = StringBuilder()
        for (i in clean.indices) {
            val cur = clean[i]
            out.append(cur)
            if (i == clean.size - 1) break
            val next = clean[i + 1]
            val wrapped = if (useFlags) {
                flags!![i]
            } else {
                cols > 0 && cur.length >= cols && !isPromptLine(cur)
            }
            val join = wrapped && cur.isNotEmpty() && next.isNotEmpty() && !isPromptLine(next)
            if (!join) out.append('\n')
        }
        return out.toString()
    }

    /** Trailing-whitespace trim per line without joining. */
    fun trimLineEnds(text: String): String =
        text.split('\n').joinToString("\n") { it.trimEnd() }

    /**
     * Standard copy cleanup: strip ANSI, then (when [smartJoin]) glue soft-wrapped lines
     * back together using the column-width heuristic, otherwise trim line ends only.
     */
    fun smartJoin(
        lines: List<String>,
        cols: Int,
        smartJoin: Boolean,
        wraps: List<Boolean>? = null,
    ): String {
        val clean = lines.map { stripAnsi(it) }
        return if (smartJoin) {
            joinWrappedLines(clean, cols, wraps)
        } else {
            trimLineEnds(clean.joinToString("\n"))
        }
    }

    // ---------------------------------------------------------------- prompt splitting

    private val PROMPT_REGEX = Regex(
        "^(?:\\[[^\\]]{1,80}\\][#$]" +                          // [user@host ~]$
            "|[\\w.+-]+@[\\w.+-]+(?::[^\\s$#]*)?[#$]" +          // user@host:~$
            "|[#$])[ \\t]?"
    )

    /** True when the line starts with a shell prompt like `demo@yuy:~$ `, `[u@h ~]# `, `$ `. */
    fun isPromptLine(line: String): Boolean = PROMPT_REGEX.matchAt(line, 0) != null

    /** Text after the prompt prefix, or null if not a prompt line. */
    fun promptRemainder(line: String): String? {
        val m = PROMPT_REGEX.matchAt(line, 0) ?: return null
        return line.substring(m.range.last + 1)
    }

    /**
     * Extract the output of the most recent command, split by prompt lines.
     * Returns null when no prompt line is found (caller falls back to copying the screen).
     */
    fun extractLastCommandOutput(lines: List<String>): String? {
        val idx = lines.indices.filter { isPromptLine(lines[it]) }
        if (idx.isEmpty()) return null
        val last = idx.last()
        if (idx.size >= 2) {
            val prev = idx[idx.size - 2]
            if (prev + 1 > last - 1) return null
            return lines.subList(prev + 1, last).joinToString("\n").trim().ifEmpty { null }
        }
        // Only one prompt line on screen: anything after it is its output.
        if (last + 1 > lines.lastIndex) return null
        return lines.subList(last + 1, lines.size).joinToString("\n").trim().ifEmpty { null }
    }

    // ---------------------------------------------------------------- link detection

    private val IPV4_REGEX = Regex("(?<![\\d.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\d.])")
    private val IPV6_REGEX = Regex("(?<![0-9A-Fa-f:.])(?:[0-9A-Fa-f]{0,4}:){2,8}[0-9A-Fa-f]{0,4}(?![0-9A-Fa-f:.])")
    private val PATH_REGEX = Regex(
        "(?<![\\w./@-])(?:(?:~|\\.{1,2})/[A-Za-z0-9._@+\\-]+(?:/[A-Za-z0-9._@+\\-]+)*" +
            "|/[A-Za-z0-9._@+\\-]+/[A-Za-z0-9._@+\\-]+(?:/[A-Za-z0-9._@+\\-]+)*)"
    )
    private val GIT_HASH_REGEX = Regex("\\b[0-9a-f]{7,40}\\b")

    private fun isValidIpv4(s: String): Boolean =
        s.split('.').all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }

    private fun isValidIpv6(s: String): Boolean {
        if (s.count { it == ':' } < 2) return false
        if (s.any { it != ':' && it !in "0123456789abcdefABCDEF" }) return false
        val dbl = s.indexOf("::")
        if (dbl >= 0 && s.indexOf("::", dbl + 1) >= 0) return false
        val groups = if (dbl >= 0) {
            val left = if (dbl == 0) emptyList() else s.substring(0, dbl).split(':')
            val right = if (dbl + 2 >= s.length) emptyList() else s.substring(dbl + 2).split(':')
            left + right
        } else {
            s.split(':')
        }
        if (groups.any { it.isEmpty() || it.length > 4 }) return false
        return if (dbl >= 0) groups.size < 8 else groups.size == 8
    }

    /**
     * All clickable spans in [text]. Overlapping matches are resolved preferring the
     * earliest start and the longest match; URL > IPv6 > IPv4 > path > git hash on ties.
     * Deliberately conservative to avoid underlining ordinary prose.
     */
    fun detectLinks(text: String): List<DetectedLink> {
        if (text.isEmpty()) return emptyList()
        val all = ArrayList<DetectedLink>()
        for (m in TerminalLine.URL_REGEX.findAll(text)) {
            val trimmed = m.value.trimDetectedUrl()
            if (trimmed.isNotEmpty()) {
                all += DetectedLink(m.range.first, m.range.first + trimmed.length, trimmed, LinkKind.URL)
            }
        }
        for (m in IPV6_REGEX.findAll(text)) {
            if (isValidIpv6(m.value)) all += DetectedLink(m.range.first, m.range.last + 1, m.value, LinkKind.IPV6)
        }
        for (m in IPV4_REGEX.findAll(text)) {
            if (isValidIpv4(m.value)) all += DetectedLink(m.range.first, m.range.last + 1, m.value, LinkKind.IPV4)
        }
        for (m in PATH_REGEX.findAll(text)) {
            all += DetectedLink(m.range.first, m.range.last + 1, m.value, LinkKind.PATH)
        }
        for (m in GIT_HASH_REGEX.findAll(text)) {
            if (m.value.any { it in 'a'..'f' }) {
                all += DetectedLink(m.range.first, m.range.last + 1, m.value, LinkKind.GIT_HASH)
            }
        }
        if (all.isEmpty()) return emptyList()
        val kindRank = mapOf(
            LinkKind.URL to 0, LinkKind.IPV6 to 1, LinkKind.IPV4 to 2, LinkKind.PATH to 3, LinkKind.GIT_HASH to 4,
        )
        val sorted = all.sortedWith(
            compareBy<DetectedLink> { it.start }
                .thenBy { kindRank[it.kind] ?: 9 }
                .thenByDescending { it.endExclusive - it.start }
        )
        val result = ArrayList<DetectedLink>()
        var cursor = 0
        for (link in sorted) {
            if (link.start < cursor) continue
            result += link
            cursor = link.endExclusive
        }
        return result
    }

    /** The detected link covering [col], if any. */
    fun linkAt(text: String, col: Int): DetectedLink? =
        detectLinks(text).firstOrNull { col >= it.start && col < it.endExclusive }
}
