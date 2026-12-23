package com.yuy.ssh.ui.sftp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeHighlightTest {

    private fun kinds(text: String, lang: CodeLang): List<Pair<String, TokenKind>> =
        CodeHighlight.spans(text, lang).map { text.substring(it.start, it.end) to it.kind }

    @Test
    fun language_by_extension() {
        assertEquals(CodeLang.SHELL, CodeHighlight.langFor("deploy.sh"))
        assertEquals(CodeLang.SHELL, CodeHighlight.langFor("x.BASH"))
        assertEquals(CodeLang.YAML, CodeHighlight.langFor("docker-compose.yml"))
        assertEquals(CodeLang.YAML, CodeHighlight.langFor("config.yaml"))
        assertEquals(CodeLang.JSON, CodeHighlight.langFor("package.json"))
        assertEquals(CodeLang.CONF, CodeHighlight.langFor("nginx.conf"))
        assertEquals(CodeLang.CONF, CodeHighlight.langFor("app.properties"))
        assertNull(CodeHighlight.langFor("notes.txt"))
        assertNull(CodeHighlight.langFor("README"))
    }

    @Test
    fun large_file_limit_is_500kb() {
        assertFalse(CodeHighlight.isTooLarge("a".repeat(CodeHighlight.MAX_HIGHLIGHT_CHARS)))
        assertTrue(CodeHighlight.isTooLarge("a".repeat(CodeHighlight.MAX_HIGHLIGHT_CHARS + 1)))
        assertEquals(500 * 1024, CodeHighlight.MAX_HIGHLIGHT_CHARS)
    }

    @Test
    fun shell_vars_and_loop_keywords() {
        val d = "$"
        val src = "for f in a b; do echo \"hi ${d}ext\"; done; n=${d}{#arr[@]}"
        val got = kinds(src, CodeLang.SHELL)
        assertTrue(got.contains("for" to TokenKind.KEYWORD))
        assertTrue(got.contains("in" to TokenKind.KEYWORD))
        assertTrue(got.contains("do" to TokenKind.KEYWORD))
        assertTrue(got.contains("done" to TokenKind.KEYWORD))
        assertTrue(got.contains("\"hi ${d}ext\"" to TokenKind.STRING))
        assertTrue(got.contains("${d}{#arr[@]}" to TokenKind.KEYWORD))
    }

    @Test
    fun shell_tokens_actual() {
        val src = "if [ 2 -gt 1 ]; then\n  export A=\"x # not comment\" # tail\nfi"
        val got = kinds(src, CodeLang.SHELL)
        assertTrue(got.contains("if" to TokenKind.KEYWORD))
        assertTrue(got.contains("export" to TokenKind.KEYWORD))
        assertTrue(got.contains("2" to TokenKind.NUMBER))
        assertTrue(got.contains("\"x # not comment\"" to TokenKind.STRING))
        assertTrue(got.contains("# tail" to TokenKind.COMMENT))
        assertTrue(got.contains("fi" to TokenKind.KEYWORD))
        assertFalse(got.any { it.first == "echo" })
    }

    @Test
    fun yaml_keys_strings_numbers_bools_comments() {
        val src = """# compose
services:
  web:
    image: "nginx:1.25"
    ports: 8080
    restart: always
    enabled: true
name: 'demo'
"""
        val got = kinds(src, CodeLang.YAML)
        assertTrue(got.contains("# compose" to TokenKind.COMMENT))
        assertTrue(got.contains("services" to TokenKind.KEY))
        assertTrue(got.contains("image" to TokenKind.KEY))
        assertTrue(got.contains("\"nginx:1.25\"" to TokenKind.STRING))
        assertTrue(got.contains("8080" to TokenKind.NUMBER))
        assertTrue(got.contains("true" to TokenKind.KEYWORD))
        assertTrue(got.contains("'demo'" to TokenKind.STRING))
        assertTrue(got.contains("always" to TokenKind.STRING))
    }

    @Test
    fun yaml_list_items_and_inline_comment() {
        val src = "    - name: item1 # first\n      value: 3"
        val got = kinds(src, CodeLang.YAML)
        assertTrue(got.contains("name" to TokenKind.KEY))
        assertTrue(got.contains("item1" to TokenKind.STRING))
        assertTrue(got.contains("# first" to TokenKind.COMMENT))
        assertTrue(got.contains("value" to TokenKind.KEY))
        assertTrue(got.contains("3" to TokenKind.NUMBER))
    }

    @Test
    fun json_keys_vs_string_values() {
        val src = """{"name": "demo", "port": 22, "tls": true, "list": ["a", -1.5, null]}"""
        val got = kinds(src, CodeLang.JSON)
        val keys = got.filter { it.second == TokenKind.KEY }.map { it.first }
        assertEquals(listOf("\"name\"", "\"port\"", "\"tls\"", "\"list\""), keys)
        assertTrue(got.contains("\"demo\"" to TokenKind.STRING))
        assertTrue(got.contains("22" to TokenKind.NUMBER))
        assertTrue(got.contains("-1.5" to TokenKind.NUMBER))
        assertTrue(got.contains("true" to TokenKind.KEYWORD))
        assertTrue(got.contains("null" to TokenKind.KEYWORD))
    }

    @Test
    fun conf_sections_keys_comments() {
        val src = """# nginx
[server]
listen = 80
enabled=yes ; inline
server_name "a.example.com"
"""
        val got = kinds(src, CodeLang.CONF)
        assertTrue(got.contains("# nginx" to TokenKind.COMMENT))
        assertTrue(got.contains("[server]" to TokenKind.KEY))
        assertTrue(got.contains("listen" to TokenKind.KEY))
        assertTrue(got.contains("80" to TokenKind.NUMBER))
        assertTrue(got.contains("enabled" to TokenKind.KEY))
        assertTrue(got.contains("yes" to TokenKind.KEYWORD))
        assertTrue(got.contains("; inline" to TokenKind.COMMENT))
        assertTrue(got.contains("\"a.example.com\"" to TokenKind.STRING))
    }
}
