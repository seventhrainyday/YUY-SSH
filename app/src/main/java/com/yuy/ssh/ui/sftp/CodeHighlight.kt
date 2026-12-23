package com.yuy.ssh.ui.sftp

/** 6D.2: 在线编辑的轻量词法高亮（只看文件名后缀，不做语义/LSP）。 */
enum class CodeLang(val label: String) {
    SHELL("Shell"),
    YAML("YAML"),
    JSON("JSON"),
    CONF("conf"),
}

enum class TokenKind { KEYWORD, STRING, COMMENT, NUMBER, KEY }

data class TokenSpan(val start: Int, val end: Int, val kind: TokenKind)

object CodeHighlight {
    /** 超过这个大小（字符数）自动关闭高亮，防编辑卡顿。 */
    const val MAX_HIGHLIGHT_CHARS = 500 * 1024

    fun langFor(fileName: String): CodeLang? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "sh", "bash", "zsh" -> CodeLang.SHELL
            "yml", "yaml" -> CodeLang.YAML
            "json" -> CodeLang.JSON
            "conf", "cfg", "ini", "properties", "service", "env", "toml" -> CodeLang.CONF
            else -> null
        }
    }

    fun isTooLarge(text: CharSequence): Boolean = text.length > MAX_HIGHLIGHT_CHARS

    /** 返回按起点排序、互不重叠的 token 区间。未知语言返回空。 */
    fun spans(text: String, lang: CodeLang): List<TokenSpan> = when (lang) {
        CodeLang.SHELL -> shell(text)
        CodeLang.YAML -> yaml(text)
        CodeLang.JSON -> json(text)
        CodeLang.CONF -> conf(text)
    }

    private val SHELL_KEYWORDS = setOf(
        "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done",
        "case", "esac", "in", "function", "select", "time", "return", "export", "local", "readonly",
    )
    private val BOOL_WORDS = setOf("true", "false", "null", "yes", "no", "on", "off", "~")

    private fun isWord(c: Char) = c.isLetterOrDigit() || c == '_' || c == '-' || c == '.'
    private fun isIdentStart(c: Char) = c.isLetter() || c == '_'

    private fun shell(text: String): List<TokenSpan> {
        val out = ArrayList<TokenSpan>()
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                c == '\n' -> i++
                c == '#' && (i == 0 || text[i - 1].isWhitespace() || text[i - 1] == ';' || text[i - 1] == '&' || text[i - 1] == '|') -> {
                    val e = text.indexOf('\n', i).let { if (it < 0) n else it }
                    out += TokenSpan(i, e, TokenKind.COMMENT)
                    i = e
                }
                c == '"' || c == '\'' || c == '`' -> {
                    val e = scanQuoted(text, i, c, escapes = c != '\'')
                    out += TokenSpan(i, e, TokenKind.STRING)
                    i = e
                }
                c == '$' -> {
                    val e = scanVar(text, i)
                    if (e > i + 1) out += TokenSpan(i, e, TokenKind.KEYWORD)
                    i = e.coerceAtLeast(i + 1)
                }
                c.isDigit() && (i == 0 || !isWord(text[i - 1])) -> {
                    var j = i
                    while (j < n && (text[j].isDigit() || text[j] == '.')) j++
                    out += TokenSpan(i, j, TokenKind.NUMBER)
                    i = j
                }
                isIdentStart(c) && (i == 0 || !isWord(text[i - 1])) -> {
                    var j = i
                    while (j < n && isWord(text[j])) j++
                    val w = text.substring(i, j)
                    if (w in SHELL_KEYWORDS) out += TokenSpan(i, j, TokenKind.KEYWORD)
                    i = j
                }
                else -> i++
            }
        }
        return out
    }

    private fun scanQuoted(text: String, start: Int, quote: Char, escapes: Boolean): Int {
        var i = start + 1
        val n = text.length
        while (i < n) {
            val c = text[i]
            if (escapes && c == '\\' && i + 1 < n) { i += 2; continue }
            if (c == quote) return i + 1
            if (c == '\n' && quote != '`') return i // 未闭合，止于行尾
            i++
        }
        return n
    }

    private fun scanVar(text: String, start: Int): Int {
        val n = text.length
        if (start + 1 >= n) return start + 1
        if (text[start + 1] == '{') {
            val e = text.indexOf('}', start + 2)
            return if (e < 0) n else e + 1
        }
        var j = start + 1
        if (j < n && (text[j].isLetter() || text[j] == '_')) {
            while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
            return j
        }
        // $1 $? $@ $# 等单字符特殊变量
        return start + 2
    }

    private fun json(text: String): List<TokenSpan> {
        val out = ArrayList<TokenSpan>()
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                c == '"' -> {
                    val e = scanQuoted(text, i, '"', escapes = true)
                    // 后面第一个非空白字符是 ':' → 键
                    var j = e
                    while (j < n && (text[j] == ' ' || text[j] == '\t' || text[j] == '\n' || text[j] == '\r')) j++
                    val kind = if (j < n && text[j] == ':') TokenKind.KEY else TokenKind.STRING
                    out += TokenSpan(i, e, kind)
                    i = e
                }
                c == '-' && i + 1 < n && text[i + 1].isDigit() -> {
                    var j = i + 1
                    while (j < n && (text[j].isDigit() || text[j] == '.' || text[j] == 'e' || text[j] == 'E' || text[j] == '+' || text[j] == '-')) j++
                    out += TokenSpan(i, j, TokenKind.NUMBER)
                    i = j
                }
                c.isDigit() -> {
                    var j = i
                    while (j < n && (text[j].isDigit() || text[j] == '.' || text[j] == 'e' || text[j] == 'E' || text[j] == '+' || text[j] == '-')) j++
                    out += TokenSpan(i, j, TokenKind.NUMBER)
                    i = j
                }
                c.isLetter() -> {
                    var j = i
                    while (j < n && text[j].isLetter()) j++
                    if (text.substring(i, j) in setOf("true", "false", "null")) out += TokenSpan(i, j, TokenKind.KEYWORD)
                    i = j
                }
                else -> i++
            }
        }
        return out
    }

    /** 找出行内注释起点（不在引号内，且位于行首或空白之后）。没有返回 -1。 */
    private fun commentStart(line: String, marks: String): Int {
        var quote: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (quote != null) {
                if (c == '\\' && quote == '"') { i += 2; continue }
                if (c == quote) quote = null
                i++
                continue
            }
            if (c == '"' || c == '\'') { quote = c; i++; continue }
            if (c in marks && (i == 0 || line[i - 1].isWhitespace())) return i
            i++
        }
        return -1
    }

    private fun yaml(text: String): List<TokenSpan> {
        val out = ArrayList<TokenSpan>()
        var lineStart = 0
        for (raw in text.split('\n')) {
            val line = raw
            val cs = commentStart(line, "#")
            val codeEnd = if (cs >= 0) cs else line.length
            if (cs >= 0) out += TokenSpan(lineStart + cs, lineStart + line.length, TokenKind.COMMENT)

            // 键：^\s*(-\s+)?([^:#\s][^:#]*?)\s*:
            var i = 0
            while (i < codeEnd && line[i].isWhitespace()) i++
            if (i < codeEnd && line[i] == '-' && (i + 1 >= codeEnd || line[i + 1].isWhitespace())) {
                i++
                while (i < codeEnd && line[i].isWhitespace()) i++
            }
            val keyStart = i
            var keyEnd = -1
            run {
                var j = i
                while (j < codeEnd) {
                    val c = line[j]
                    if (c == '"' || c == '\'') break
                    if (c == ':' && (j + 1 >= codeEnd || line[j + 1].isWhitespace())) { keyEnd = j; break }
                    if (c == '#' || c == '{' || c == '[') break
                    j++
                }
            }
            if (keyEnd > keyStart) {
                var ke = keyEnd
                while (ke > keyStart && line[ke - 1].isWhitespace()) ke--
                out += TokenSpan(lineStart + keyStart, lineStart + ke, TokenKind.KEY)
                scanInline(line, keyEnd + 1, codeEnd, lineStart, BOOL_WORDS, allowBareWords = true, out = out)
            } else {
                scanInline(line, keyStart, codeEnd, lineStart, BOOL_WORDS, allowBareWords = true, out = out)
            }
            lineStart += raw.length + 1
        }
        return out
    }

    private fun conf(text: String): List<TokenSpan> {
        val out = ArrayList<TokenSpan>()
        var lineStart = 0
        for (line in text.split('\n')) {
            val cs = commentStart(line, "#;")
            val codeEnd = if (cs >= 0) cs else line.length
            if (cs >= 0) out += TokenSpan(lineStart + cs, lineStart + line.length, TokenKind.COMMENT)
            var i = 0
            while (i < codeEnd && line[i].isWhitespace()) i++
            if (i < codeEnd && line[i] == '[') {
                val e = line.indexOf(']', i)
                if (e in (i + 1) until codeEnd) {
                    out += TokenSpan(lineStart + i, lineStart + e + 1, TokenKind.KEY)
                    i = e + 1
                }
            } else {
                var j = i
                while (j < codeEnd && (isWord(line[j]) || line[j] == ' ')) j++
                var k = j
                while (k < codeEnd && line[k] == ' ') k++
                if (j > i && k < codeEnd && (line[k] == '=' || line[k] == ':')) {
                    var ke = j
                    while (ke > i && line[ke - 1] == ' ') ke--
                    out += TokenSpan(lineStart + i, lineStart + ke, TokenKind.KEY)
                    scanInline(line, k + 1, codeEnd, lineStart, BOOL_WORDS, allowBareWords = false, out = out)
                } else {
                    scanInline(line, i, codeEnd, lineStart, BOOL_WORDS, allowBareWords = false, out = out)
                }
            }
            lineStart += line.length + 1
        }
        return out
    }

    /** 扫描行内剩余部分：字符串、数字、布尔/空值关键字（YAML 还认任意裸词为字符串值）。 */
    private fun scanInline(
        line: String,
        from: Int,
        end: Int,
        base: Int,
        bools: Set<String>,
        allowBareWords: Boolean,
        out: MutableList<TokenSpan>,
    ) {
        var i = from
        while (i < end) {
            val c = line[i]
            when {
                c == '"' || c == '\'' -> {
                    var j = i + 1
                    while (j < end) {
                        if (c == '"' && line[j] == '\\' && j + 1 < end) { j += 2; continue }
                        if (line[j] == c) { j++; break }
                        j++
                    }
                    out += TokenSpan(base + i, base + j.coerceAtMost(end), TokenKind.STRING)
                    i = j
                }
                allowBareWords && (isIdentStart(c) || c == '~') && (i == from || line[i - 1].isWhitespace()) -> {
                    var j = i
                    while (j < end && (isWord(line[j]) || line[j] == '~')) j++
                    val w = line.substring(i, j)
                    if (w in bools) out += TokenSpan(base + i, base + j, TokenKind.KEYWORD)
                    else out += TokenSpan(base + i, base + j, TokenKind.STRING)
                    i = j
                }
                c.isDigit() && (i == from || !isWord(line[i - 1])) -> {
                    var j = i
                    while (j < end && (line[j].isDigit() || line[j] == '.' || line[j] == '_')) j++
                    out += TokenSpan(base + i, base + j, TokenKind.NUMBER)
                    i = j
                }
                c.isLetter() -> {
                    var j = i
                    while (j < end && isWord(line[j])) j++
                    if (line.substring(i, j) in bools) out += TokenSpan(base + i, base + j, TokenKind.KEYWORD)
                    i = j
                }
                else -> i++
            }
        }
    }
}
