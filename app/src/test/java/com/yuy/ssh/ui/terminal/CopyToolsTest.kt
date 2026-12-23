package com.yuy.ssh.ui.terminal

import org.connectbot.terminal.LinkKind
import org.connectbot.terminal.TerminalCopyTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyToolsTest {

    // ------------------------------------------------------------ wrapped-line join

    @Test
    fun joins_a_line_that_fills_the_column_width() {
        val lines = listOf("0123456789", "abcdef")
        assertEquals("0123456789abcdef", TerminalCopyTools.joinWrappedLines(lines, cols = 10))
    }

    @Test
    fun does_not_join_a_short_line() {
        val lines = listOf("hello", "world")
        assertEquals("hello\nworld", TerminalCopyTools.joinWrappedLines(lines, cols = 10))
    }

    @Test
    fun joins_multiple_wrapped_physical_lines() {
        val lines = listOf("0123456789", "0123456789", "xyz")
        assertEquals("01234567890123456789xyz", TerminalCopyTools.joinWrappedLines(lines, cols = 10))
    }

    @Test
    fun trims_trailing_whitespace_while_joining() {
        val lines = listOf("abc   ", "def")
        assertEquals("abc\ndef", TerminalCopyTools.joinWrappedLines(lines, cols = 10))
        // A line is only considered "full" by its raw length, so trailing spaces count.
        assertEquals("abcdef", TerminalCopyTools.joinWrappedLines(listOf("abc   ", "def"), cols = 3))
    }

    @Test
    fun smart_join_toggle_off_keeps_newlines() {
        val lines = listOf("0123456789", "abcdef")
        assertEquals("0123456789\nabcdef", TerminalCopyTools.smartJoin(lines, 10, smartJoin = false))
        assertEquals("0123456789abcdef", TerminalCopyTools.smartJoin(lines, 10, smartJoin = true))
    }

    @Test
    fun empties_are_handled() {
        assertEquals("", TerminalCopyTools.joinWrappedLines(emptyList(), 10))
        assertEquals("a\n\nb", TerminalCopyTools.joinWrappedLines(listOf("a", "", "b"), 10))
    }

    // ------------------------------------------------------------ ANSI stripping

    @Test
    fun strips_csi_colour_and_cursor_escapes() {
        val raw = "\u001B[31mERROR\u001B[0m: \u001B[1;33mdisk full\u001B[0m"
        assertEquals("ERROR: disk full", TerminalCopyTools.stripAnsi(raw))
    }

    @Test
    fun strips_osc_title_and_hyperlink_sequences() {
        val raw = "\u001B]0;title\u0007\u001B]8;;https://example.com\u001B\\link\u001B]8;;\u001B\\"
        assertEquals("link", TerminalCopyTools.stripAnsi(raw))
    }

    @Test
    fun leaves_plain_text_untouched() {
        assertEquals("plain text 123\nsecond line", TerminalCopyTools.stripAnsi("plain text 123\nsecond line"))
    }

    // ------------------------------------------------------------ link detection: URL

    @Test
    fun detects_https_url_and_trims_trailing_punctuation() {
        val links = TerminalCopyTools.detectLinks("see https://example.com/a/b?x=1 for details")
        assertEquals(1, links.size)
        assertEquals(LinkKind.URL, links[0].kind)
        assertEquals("https://example.com/a/b?x=1", links[0].text)
    }

    @Test
    fun url_text_maps_back_to_columns() {
        val line = "see https://example.com/a/b?x=1 for details"
        val link = TerminalCopyTools.linkAt(line, line.indexOf("https") + 3)
        assertNotNull(link)
        assertEquals(LinkKind.URL, link!!.kind)
        assertNull(TerminalCopyTools.linkAt(line, line.indexOf("details")))
    }

    // ------------------------------------------------------------ link detection: IP

    @Test
    fun detects_ipv4_but_rejects_out_of_range_octets() {
        val ok = TerminalCopyTools.detectLinks("ping 192.168.1.20 now")
        assertEquals(1, ok.size)
        assertEquals(LinkKind.IPV4, ok[0].kind)
        assertEquals("192.168.1.20", ok[0].text)

        assertTrue(TerminalCopyTools.detectLinks("version 999.1.1.1 released").none { it.kind == LinkKind.IPV4 })
    }

    @Test
    fun detects_ipv6_and_ignores_plain_times() {
        val v6 = TerminalCopyTools.detectLinks("addr fe80::1ff:fe23:4567:890a up")
        assertEquals(1, v6.size)
        assertEquals(LinkKind.IPV6, v6[0].kind)

        assertTrue(TerminalCopyTools.detectLinks("time 12:34:56 done").none { it.kind == LinkKind.IPV6 })
    }

    // ------------------------------------------------------------ link detection: path

    @Test
    fun detects_absolute_relative_and_home_paths() {
        val links = TerminalCopyTools.detectLinks("open /usr/local/bin/tool and ./src/main.kt and ~/notes/todo.txt")
        assertEquals(3, links.size)
        assertTrue(links.all { it.kind == LinkKind.PATH })
        assertEquals(
            listOf("/usr/local/bin/tool", "./src/main.kt", "~/notes/todo.txt"),
            links.map { it.text },
        )
    }

    @Test
    fun does_not_treat_word_slash_word_as_path() {
        assertTrue(TerminalCopyTools.detectLinks("and/or maybe").none { it.kind == LinkKind.PATH })
        assertTrue(TerminalCopyTools.detectLinks("a single / slash").none { it.kind == LinkKind.PATH })
    }

    // ------------------------------------------------------------ link detection: git hash

    @Test
    fun detects_short_git_hash_but_not_plain_words_or_numbers() {
        val h = TerminalCopyTools.detectLinks("commit 3f2a1b9c fixed the bug")
        assertEquals(1, h.size)
        assertEquals(LinkKind.GIT_HASH, h[0].kind)
        assertEquals("3f2a1b9c", h[0].text)

        assertTrue(TerminalCopyTools.detectLinks("hello world, nothing to see").isEmpty())
        assertTrue(TerminalCopyTools.detectLinks("build 20231207 ok").none { it.kind == LinkKind.GIT_HASH })
        assertTrue(TerminalCopyTools.detectLinks("abc123 small").none { it.kind == LinkKind.GIT_HASH })
    }

    @Test
    fun url_wins_over_hash_inside_it() {
        val links = TerminalCopyTools.detectLinks("https://example.com/3f2a1b9c")
        assertEquals(1, links.size)
        assertEquals(LinkKind.URL, links[0].kind)
    }

    // ------------------------------------------------------------ prompt splitting

    @Test
    fun extracts_output_of_the_last_command() {
        val lines = listOf(
            "demo@yuy:~$ ls",
            "ran: ls",
            "demo@yuy:~$ ",
        )
        assertEquals("ran: ls", TerminalCopyTools.extractLastCommandOutput(lines))
    }

    @Test
    fun extracts_multi_line_output_up_to_the_current_prompt() {
        val lines = listOf(
            "demo@yuy:~$ cat f",
            "line one",
            "line two",
            "demo@yuy:~$ ",
        )
        assertEquals("line one\nline two", TerminalCopyTools.extractLastCommandOutput(lines))
    }

    @Test
    fun prompt_splitting_also_works_for_root_and_bracket_prompts() {
        assertEquals(
            "ok",
            TerminalCopyTools.extractLastCommandOutput(listOf("root@host:/var# ls", "ok", "root@host:/var# ")),
        )
        assertEquals(
            "done",
            TerminalCopyTools.extractLastCommandOutput(listOf("[user@host ~]$ make", "done", "[user@host ~]$ ")),
        )
    }

    @Test
    fun returns_null_when_no_prompt_is_present() {
        assertNull(TerminalCopyTools.extractLastCommandOutput(listOf("just some", "output lines")))
        assertNull(TerminalCopyTools.extractLastCommandOutput(emptyList()))
    }

    @Test
    fun returns_null_when_there_is_no_output_between_prompts() {
        assertNull(TerminalCopyTools.extractLastCommandOutput(listOf("demo@yuy:~$ ls", "demo@yuy:~$ ")))
    }

    @Test
    fun prompt_remainder_gives_the_typed_command() {
        assertEquals("ls -la", TerminalCopyTools.promptRemainder("demo@yuy:~$ ls -la"))
        assertNull(TerminalCopyTools.promptRemainder("plain output"))
    }

    // ------------------------------------------------------------ word boundary charset

    @Test
    fun word_boundaries_cover_paths_ips_and_urls_as_one_token() {
        val url = "see https://example.com/a/b now"
        val r1 = TerminalCopyTools.wordBounds(url, url.indexOf("example"))
        assertEquals("https://example.com/a/b", url.substring(r1.first, r1.last + 1))

        val ip = "ping 10.0.0.5 -c 1"
        val r2 = TerminalCopyTools.wordBounds(ip, ip.indexOf("10.0"))
        assertEquals("10.0.0.5", ip.substring(r2.first, r2.last + 1))

        val path = "run /usr/bin/env python"
        val r3 = TerminalCopyTools.wordBounds(path, path.indexOf("bin"))
        assertEquals("/usr/bin/env", path.substring(r3.first, r3.last + 1))
    }

    @Test
    fun word_boundary_matches_ascii_identifiers() {
        val s = "value = foo_bar-1;"
        val r = TerminalCopyTools.wordBounds(s, s.indexOf("foo"))
        assertEquals("foo_bar-1", s.substring(r.first, r.last + 1))
    }
}
