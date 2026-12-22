package com.yuy.ssh.ssh

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** One diagnostic step of a connection test. */
enum class TestStep { DNS, TCP, HANDSHAKE, HOSTKEY, AUTH }

data class TestStepResult(val step: TestStep, val ok: Boolean, val detail: String)

data class TestReport(val steps: List<TestStepResult>, val success: Boolean) {
    fun step(step: TestStep): TestStepResult? = steps.lastOrNull { it.step == step }
}

/**
 * Phased SSH connection diagnostics: DNS -> TCP -> SSH handshake -> host key -> auth.
 * Reports each step as it completes (via [onStep]) so the UI can stream progress.
 */
object ConnectionTester {

    suspend fun test(
        config: SshConnectConfig,
        knownFingerprint: String? = null,
        timeoutMs: Int = 8_000,
        onStep: (TestStepResult) -> Unit = {},
    ): TestReport = withContext(Dispatchers.IO) {
        val steps = mutableListOf<TestStepResult>()
        fun add(step: TestStep, ok: Boolean, detail: String) {
            val r = TestStepResult(step, ok, detail)
            steps += r
            onStep(r)
        }
        fun report(success: Boolean) = TestReport(steps.toList(), success)

        // 1) DNS
        val addrs = try {
            InetAddress.getAllByName(config.host)
        } catch (e: Throwable) {
            null
        }
        if (addrs == null || addrs.isEmpty()) {
            add(TestStep.DNS, false, "无法解析主机名 ${config.host}")
            return@withContext report(false)
        }
        val firstAddr = addrs.first().hostAddress ?: config.host
        add(TestStep.DNS, true, if (addrs.size > 1) "$firstAddr 等 ${addrs.size} 个地址" else firstAddr)

        // 2) TCP
        val t0 = System.nanoTime()
        try {
            Socket().use { it.connect(InetSocketAddress(config.host, config.port), timeoutMs) }
        } catch (e: Throwable) {
            add(TestStep.TCP, false, "连接 ${config.host}:${config.port} 失败：${e.message ?: e.javaClass.simpleName}")
            return@withContext report(false)
        }
        add(TestStep.TCP, true, "${(System.nanoTime() - t0) / 1_000_000} ms")

        // 3-5) handshake / host key / auth via the real engine
        var seen: HostKeyInfo? = null
        var err: Throwable? = null
        val handle = try {
            JschEngine().open(
                config = config.copy(connectTimeoutMs = timeoutMs),
                verifier = { info ->
                    seen = info
                    true
                },
                onOutput = {},
                onDisconnected = {},
            )
        } catch (e: Throwable) {
            err = e
            null
        }

        val info = seen
        if (handle != null) {
            add(TestStep.HANDSHAKE, true, "握手成功")
            if (info != null && knownFingerprint != null && knownFingerprint != info.sha256Fingerprint) {
                add(TestStep.HOSTKEY, false, "指纹变更：现在是 ${info.sha256Fingerprint}，已记录的是 $knownFingerprint")
                runCatching { handle.close() }
                return@withContext report(false)
            }
            if (info != null) {
                add(TestStep.HOSTKEY, true, "${info.keyType} ${info.sha256Fingerprint}")
            }
            add(TestStep.AUTH, true, "认证成功")
            runCatching { handle.close() }
            return@withContext report(true)
        }

        if (info == null) {
            add(TestStep.HANDSHAKE, false, "SSH 握手失败：${err?.message ?: err?.javaClass?.simpleName ?: "未知错误"}")
            return@withContext report(false)
        }

        add(TestStep.HANDSHAKE, true, "握手成功")
        add(TestStep.HOSTKEY, true, "${info.keyType} ${info.sha256Fingerprint}")
        add(TestStep.AUTH, false, "认证失败：${err?.message ?: "用户名 / 密码 / 私钥不正确"}")
        return@withContext report(false)
    }
}
