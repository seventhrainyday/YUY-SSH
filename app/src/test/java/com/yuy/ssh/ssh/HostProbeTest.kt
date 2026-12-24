package com.yuy.ssh.ssh

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

class HostProbeTest {

    @Test
    fun probe_open_port_returns_latency() = runBlocking {
        val ss = ServerSocket(0)
        val port = ss.localPort
        val t = thread {
            runCatching { ss.accept().use { } }
        }
        val ms = HostProbe.probe("127.0.0.1", port, 2000)
        assertNotNull(ms)
        assertTrue(ms!! >= 0)
        runCatching { ss.close() }
        t.join(1000)
    }

    @Test
    fun probe_closed_port_returns_null() = runBlocking {
        val ss = ServerSocket(0)
        val port = ss.localPort
        ss.close()
        assertNull(HostProbe.probe("127.0.0.1", port, 500))
    }

    @Test
    fun probe_blank_host_returns_null() = runBlocking {
        assertNull(HostProbe.probe("", 22, 200))
    }

    @Test
    fun summarize_uses_median_of_samples() {
        assertEquals(5L to null, HostProbe.summarize(listOf(8, 5, 2)))
        assertEquals(7L to null, HostProbe.summarize(listOf(3, 10, 7)))
        assertEquals(42L to null, HostProbe.summarize(listOf(42)))
    }

    @Test
    fun summarize_rejects_empty_and_sub_millisecond_results() {
        val (m1, r1) = HostProbe.summarize(emptyList())
        assertNull(m1); assertEquals("没有有效样本", r1)
        val (m2, r2) = HostProbe.summarize(listOf(0, 0, 0))
        assertNull(m2); assertNotNull(r2); assertTrue(r2!!.contains("<1ms"))
    }

    @Test
    fun banner_probe_times_real_ssh_greeting_and_reports_address() = runBlocking {
        val server = ServerSocket(0)
        val t = thread(isDaemon = true) {
            repeat(3) {
                runCatching {
                    server.accept().use { s ->
                        s.getOutputStream().write("SSH-2.0-YUY_TEST\r\n".toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
        }
        try {
            val out = HostProbe.probeSshBanner("127.0.0.1", server.localPort, timeoutMs = 2000, samples = 3)
            assertEquals(3, out.samplesMs.size)
            assertEquals("127.0.0.1", out.address)
            assertNull(out.failure)
        } finally {
            runCatching { server.close() }
            t.join(1000)
        }
    }

    @Test
    fun banner_probe_rejects_tcp_listener_that_is_not_ssh() = runBlocking {
        // 模拟「本机 VPN/代理只接管 TCP 但不回 SSH banner」：旧 TCP connect 探测会给 2–5ms，新探测必须判失败
        val server = ServerSocket(0)
        val t = thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val s = server.accept()
                    thread(isDaemon = true) { runCatching { Thread.sleep(3000); s.close() } }
                }
            }
        }
        try {
            val out = HostProbe.probeSshBanner("127.0.0.1", server.localPort, timeoutMs = 400, samples = 1)
            assertTrue(out.samplesMs.isEmpty())
            assertNotNull(out.failure)
            assertTrue(out.failure!!.contains("banner") || out.failure!!.contains("超时"))
        } finally {
            runCatching { server.close() }
            t.join(500)
        }
    }
}
