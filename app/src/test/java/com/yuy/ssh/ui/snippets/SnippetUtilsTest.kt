package com.yuy.ssh.ui.snippets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnippetUtilsTest {

    @Test
    fun placeholders_are_extracted_once_in_order() {
        val cmd = "ssh {{user}}@{{host}} -p {{port}} # {{host}}"
        assertEquals(listOf("user", "host", "port"), SnippetUtils.placeholders(cmd))
        assertEquals(emptyList<String>(), SnippetUtils.placeholders("df -h"))
    }

    @Test
    fun render_substitutes_known_and_leaves_unknown() {
        val out = SnippetUtils.render("echo {{a}} {{b}}", mapOf("a" to "1"))
        assertEquals("echo 1 {{b}}", out)
    }

    @Test
    fun auto_run_eligibility() {
        assertTrue(SnippetUtils.autoRunEligible("tmux a", ""))
        assertFalse(SnippetUtils.autoRunEligible("echo {{x}}", ""))
        assertFalse(SnippetUtils.autoRunEligible("rm -rf /", ""))
        assertFalse(SnippetUtils.autoRunEligible("tmux a", "tmux a")) // duplicate of post-login command
        assertFalse(SnippetUtils.autoRunEligible("   ", ""))
    }

    @Test
    fun dangerous_detection() {
        assertTrue(SnippetUtils.isDangerous("rm -rf /"))
        assertTrue(SnippetUtils.isDangerous("sudo reboot"))
        assertTrue(SnippetUtils.isDangerous("mkfs.ext4 /dev/sdb"))
        assertTrue(SnippetUtils.isDangerous("dd if=/dev/zero of=/dev/sda"))
        assertFalse(SnippetUtils.isDangerous("df -h"))
        assertFalse(SnippetUtils.isDangerous("ls -la"))
        assertFalse(SnippetUtils.isDangerous("docker ps"))
    }
}
