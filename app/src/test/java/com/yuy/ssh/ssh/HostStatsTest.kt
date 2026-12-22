package com.yuy.ssh.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HostStatsTest {

    private val sample = """
        __OS Linux 6.1.0-18-amd64 x86_64
        __UPTIME 123456.78
        __LOAD 0.12 0.08 0.02 1/123 4567
        __CPU AMD EPYC 7763
        __CORES 4
        __MEMTOTAL 3937040
        __MEMAVAIL 2800000
        __DISK 41152736 12345678
    """.trimIndent()

    @Test
    fun parse_sample_output() {
        val s = HostStats.parse(sample)
        assertEquals("Linux 6.1.0-18-amd64 x86_64", s.os)
        assertEquals(123456L, s.uptimeSeconds)
        assertEquals("0.12 0.08 0.02 1/123 4567", s.loadAvg)
        assertEquals("AMD EPYC 7763", s.cpuModel)
        assertEquals(4, s.cpuCores)
        assertEquals(3937040L, s.memTotalKb)
        assertEquals(2800000L, s.memAvailableKb)
        assertEquals(1137040L, s.memUsedKb)
        assertEquals(41152736L, s.diskTotalKb)
        assertEquals(12345678L, s.diskUsedKb)
    }

    @Test
    fun parse_empty_output_is_safe() {
        val s = HostStats.parse("")
        assertEquals("", s.os)
        assertEquals(null, s.uptimeSeconds)
    }

    @Test
    fun markdown_and_helpers() {
        val s = HostStats.parse(sample)
        val md = HostStats.toMarkdown("prod-web", "root", "1.2.3.4", 22, s, now = 1_700_000_000_000L)
        assertTrue(md.startsWith("## YUY-SSH 主机诊断"))
        assertTrue(md.contains("prod-web"))
        assertTrue(md.contains("内存"))
        assertEquals("3.8 GB", HostStats.humanKb(3937040))
        assertEquals("1天 10小时", HostStats.formatUptime(123456))
    }
}
