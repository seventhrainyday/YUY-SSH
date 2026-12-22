package com.yuy.ssh.ui.connections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HostStyleTest {

    @Test
    fun avatar_color_is_stable_and_initial_derived() {
        assertEquals(HostStyle.avatarColor("生产"), HostStyle.avatarColor("生产"))
        assertNotEquals(HostStyle.avatarColor("生产"), HostStyle.avatarColor("测试"))
        assertEquals("H", HostStyle.initialOf("hello"))
        assertEquals("?", HostStyle.initialOf(""))
    }

    @Test
    fun expiry_math() {
        val day = 86_400_000L
        val now = 1_700_000_000_000L
        assertEquals(3L, HostStyle.daysLeft(now + 3 * day, now))
        assertEquals(-1L, HostStyle.daysLeft(now - 1 * day + 1000, now)) // just over a day ago
        assertEquals(null, HostStyle.daysLeft(null, now))

        assertEquals("剩 3 天", HostStyle.expiryLabel(now + 3 * day, now))
        assertEquals("今天到期", HostStyle.expiryLabel(now + 3600_000L, now))
        assertEquals("已过期 2 天", HostStyle.expiryLabel(now - 2 * day, now))
        assertEquals(null, HostStyle.expiryLabel(null, now))

        assertTrue(HostStyle.isExpiringSoon(now + 2 * day, now))
        assertFalse(HostStyle.isExpiringSoon(now + 30 * day, now))
        assertFalse(HostStyle.isExpiringSoon(now - day, now))
        assertTrue(HostStyle.isExpired(now - day, now))
        assertFalse(HostStyle.isExpired(now + day, now))
    }

    @Test
    fun last_used_labels() {
        val now = 1_700_000_000_000L
        assertEquals(null, HostStyle.lastUsedLabel(null, now))
        assertEquals("刚刚使用", HostStyle.lastUsedLabel(now - 30_000, now))
        assertEquals("5 分钟前", HostStyle.lastUsedLabel(now - 5 * 60_000, now))
        assertEquals("2 小时前", HostStyle.lastUsedLabel(now - 2 * 3_600_000, now))
        assertEquals("2 天前", HostStyle.lastUsedLabel(now - 2 * 86_400_000, now))
    }
}
