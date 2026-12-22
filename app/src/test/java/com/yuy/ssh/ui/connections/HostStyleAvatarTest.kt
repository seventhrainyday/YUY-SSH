package com.yuy.ssh.ui.connections

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4D: avatar palette must be distinguishable and keep white initials >= 4.5:1 contrast. */
class HostStyleAvatarTest {

    private fun lum(c: Color): Double {
        fun f(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = lum(a); val lb = lum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun every_avatar_colour_has_good_contrast_with_white_text() {
        assertTrue(HostStyle.avatarPalette.size >= 6)
        for (c in HostStyle.avatarPalette) {
            val ratio = contrast(c, Color.White)
            assertTrue("contrast $ratio too low", ratio >= 4.5)
        }
    }

    @Test
    fun avatar_colour_is_deterministic_and_spreads_across_groups() {
        assertEquals(HostStyle.avatarColor("生产"), HostStyle.avatarColor("生产"))
        val names = listOf("生产", "测试", "开发", "运维", "机房A", "staging", "prod")
        val distinct = names.map { HostStyle.avatarColor(it) }.distinct().size
        assertTrue("groups should not all be the same colour (distinct=$distinct)", distinct >= 3)
    }

    @Test
    fun avatar_key_prefers_group_then_host() {
        assertEquals("生产", HostStyle.avatarKey("生产", "10.0.0.1"))
        assertEquals("10.0.0.1", HostStyle.avatarKey(null, "10.0.0.1"))
        assertEquals("10.0.0.1", HostStyle.avatarKey("  ", "10.0.0.1"))
        assertNotEquals(
            HostStyle.avatarColor(HostStyle.avatarKey(null, "10.0.0.1")),
            HostStyle.avatarColor(HostStyle.avatarKey(null, "10.0.0.2")),
        )
    }
}
