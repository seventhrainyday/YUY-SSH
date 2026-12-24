package com.yuy.ssh.ui.connections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeDisplayTest {

    private val now = 1_800_000_000_000L

    @Test
    fun latency_text_rules() {
        assertEquals("", ProbeDisplay.latencyText(null))
        assertEquals("", ProbeDisplay.latencyText(HostStatus()))
        // 有效中位数
        assertEquals("128ms", ProbeDisplay.latencyText(HostStatus(online = true, latencyMs = 128, checkedAt = now)))
        // 已探测但无效（<1ms / 无 banner）→ 显示 —
        assertEquals("—", ProbeDisplay.latencyText(HostStatus(online = true, latencyMs = null, checkedAt = now, reason = "耗时 <1ms")))
        assertEquals("—", ProbeDisplay.latencyText(HostStatus(online = false, latencyMs = null, checkedAt = now)))
    }

    @Test
    fun way_and_time_labels() {
        val s = HostStatus(online = true, latencyMs = 50, checkedAt = now, kind = ProbeKind.JUMP)
        val t = ProbeDisplay.wayAndTime(s)
        assertTrue(t.startsWith("经跳板 · "))
        assertTrue(t.contains(":"))
        assertEquals("直连 · " + ProbeDisplay.wayAndTime(HostStatus(online = true, latencyMs = 50, checkedAt = now, kind = ProbeKind.DIRECT)).removePrefix("直连 · "),
            ProbeDisplay.wayAndTime(HostStatus(online = true, latencyMs = 50, checkedAt = now, kind = ProbeKind.DIRECT)))
        assertEquals("", ProbeDisplay.wayAndTime(null))
    }

    @Test
    fun stale_after_ten_minutes() {
        val fresh = HostStatus(online = true, latencyMs = 40, checkedAt = now - 10 * 60 * 1000L + 1)
        val stale = HostStatus(online = true, latencyMs = 40, checkedAt = now - 10 * 60 * 1000L - 1)
        assertFalse(ProbeDisplay.isStale(fresh, now))
        assertTrue(ProbeDisplay.isStale(stale, now))
        assertFalse(ProbeDisplay.isStale(null, now))
        assertFalse(ProbeDisplay.isStale(HostStatus(), now))
    }
}
