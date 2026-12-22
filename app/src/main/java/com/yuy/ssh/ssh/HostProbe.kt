package com.yuy.ssh.ssh

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/** Lightweight TCP reachability probe (no SSH). Returns latency in ms, or null if unreachable. */
object HostProbe {
    suspend fun probe(host: String, port: Int, timeoutMs: Int = 2000): Long? = withContext(Dispatchers.IO) {
        if (host.isBlank() || port <= 0) return@withContext null
        val start = System.nanoTime()
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), timeoutMs)
            }
            (System.nanoTime() - start) / 1_000_000L
        } catch (_: Throwable) {
            null
        }
    }
}
