package com.yuy.ssh.ssh

import kotlinx.coroutines.runBlocking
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
}
