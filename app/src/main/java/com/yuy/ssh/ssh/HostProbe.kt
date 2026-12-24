package com.yuy.ssh.ssh

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** 一次 SSH 握手探测的结果：原始采样（ms）、解析到的地址、失败原因。 */
data class SshProbeOutcome(
    val samplesMs: List<Long> = emptyList(),
    val address: String? = null,
    val failure: String? = null,
)

/**
 * 1.13 延迟探测：
 * - 旧实现只测 TCP connect；手机开 VPN/TUN（Clash 等）时 SYN 被本机代理立即接管，
 *   测到的是「到本机代理」的 2–5ms，不是链路延迟。
 * - 现在直连主机测「TCP 连接 + 读到 SSH banner（SSH-... 行）」的总耗时，读不到 banner 直接判失败
 *   （本地代理只会接受 TCP、不会回 SSH banner，所以不会被它骗过）。
 * - 跳板/代理路径用 JSch 握手（经实际路径），并标注探测方式。
 */
object HostProbe {
    /** 旧接口保留（部分调用/测试在用）：纯 TCP connect。 */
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

    /** 采样汇总：中位数；样本为空 → null + 原因；<1ms 视为异常（代理/回环假象）。 */
    fun summarize(samples: List<Long>): Pair<Long?, String?> {
        if (samples.isEmpty()) return null to "没有有效样本"
        val sorted = samples.sorted()
        val median = sorted[sorted.size / 2]
        if (median < 1) return null to "耗时 <1ms，可能被本机 VPN/代理接管或指向回环"
        return median to null
    }

    /**
     * 直连：解析 → 每个样本 = TCP 连接 + 读第一行 SSH banner 的总耗时。
     * 返回原始采样 + 解析到的 IP；全部失败时 failure 说明原因。
     */
    suspend fun probeSshBanner(
        host: String,
        port: Int,
        timeoutMs: Int = 3000,
        samples: Int = 3,
    ): SshProbeOutcome = withContext(Dispatchers.IO) {
        if (host.isBlank() || port <= 0) return@withContext SshProbeOutcome(failure = "参数无效")
        val addr: String? = runCatching { InetAddress.getByName(host).hostAddress }.getOrNull()
        val out = ArrayList<Long>()
        var failure: String? = null
        repeat(samples) {
            val r = runCatching {
                val start = System.nanoTime()
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), timeoutMs)
                    s.soTimeout = timeoutMs
                    val line = readBannerLine(s.getInputStream())
                    if (line == null) {
                        null to "未收到 SSH banner（端口不是 SSH，或连接被本机代理接管）"
                    } else {
                        val ms = (System.nanoTime() - start) / 1_000_000L
                        ms to null
                    }
                }
            }.getOrElse { e ->
                null to when (e) {
                    is java.net.SocketTimeoutException -> "超时（${timeoutMs}ms）"
                    is java.net.UnknownHostException -> "域名解析失败"
                    else -> e.message ?: e.javaClass.simpleName
                }
            }
            if (r.first != null) out += r.first!!
            if (r.second != null && failure == null) failure = r.second
        }
        SshProbeOutcome(samplesMs = out, address = addr, failure = if (out.isEmpty()) failure else null)
    }

    /** 读 SSH banner：最多 255 字节、到 '\n' 为止（RFC 允许前导空行，这里跳过空行）。 */
    private fun readBannerLine(input: InputStream): String? {
        val buf = StringBuilder()
        var total = 0
        while (total < 255) {
            val b = input.read()
            if (b < 0) break
            total++
            val c = b.toChar()
            if (c == '\n') {
                val line = buf.toString().trimEnd('\r')
                if (line.isEmpty()) { buf.setLength(0); continue }
                return if (line.startsWith("SSH-")) line else null
            }
            buf.append(c)
        }
        val line = buf.toString().trim()
        return if (line.startsWith("SSH-")) line else null
    }
}
