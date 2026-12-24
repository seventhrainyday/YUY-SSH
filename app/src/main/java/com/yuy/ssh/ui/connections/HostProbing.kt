package com.yuy.ssh.ui.connections

import android.util.Log
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.ssh.HostKeyVerifier
import com.yuy.ssh.ssh.HostProbe
import com.yuy.ssh.ssh.JschEngine
import com.yuy.ssh.ssh.SshConnectConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 1.13：探测方式判定（直连 / 跳板 / 代理）。 */
fun probeKindOf(config: SshConnectConfig?): ProbeKind = when {
    config == null -> ProbeKind.DIRECT
    config.jumpChain.isNotEmpty() -> ProbeKind.JUMP
    config.proxy != null -> ProbeKind.PROXY
    else -> ProbeKind.DIRECT
}

object HostProbeRunner {
    const val SAMPLES = 3
    const val STALE_MS = 10 * 60 * 1000L

    /**
     * 测一台主机：直连 = TCP 连接 + 读 SSH banner（3 次取中位数）；跳板/代理 = 走实际路径的 JSch 握手（3 次）。
     * 结果写 logcat（tag `HostProbe`：目标、解析地址、原始采样、中位数、方式、原因）便于对照 ping/ssh 计时。
     */
    suspend fun run(c: ConnectionEntity, config: SshConnectConfig?): HostStatus {
        val kind = probeKindOf(config)
        val (samples, address, failure) = withContext(Dispatchers.IO) {
            if (kind == ProbeKind.DIRECT || config == null) {
                val o = HostProbe.probeSshBanner(c.host, c.port, 3_000, SAMPLES)
                Triple(o.samplesMs, o.address, o.failure)
            } else {
                val list = ArrayList<Long>()
                var fail: String? = null
                repeat(SAMPLES) {
                    val ms = runCatching { JschEngine().probeHandshake(config, HostKeyVerifier { true }, 6_000) }.getOrNull()
                    if (ms != null) list += ms else if (fail == null) fail = "握手超时/失败"
                }
                Triple(list, c.host, if (list.isEmpty()) fail else null)
            }
        }
        val (median, why) = HostProbe.summarize(samples)
        val reason = when {
            median != null -> null
            samples.isEmpty() -> failure ?: why
            else -> why
        }
        val status = HostStatus(
            online = samples.isNotEmpty(),
            latencyMs = median,
            checkedAt = System.currentTimeMillis(),
            kind = kind,
            samplesMs = samples,
            reason = reason,
            address = address,
        )
        Log.i(
            "HostProbe",
            "probe host=${c.host}:${c.port} kind=${probeKindLabel(kind)} addr=$address samples=$samples median=$median reason=$reason",
        )
        return status
    }
}

/** 1.13：卡片/详情上的延迟与方式显示规则。 */
object ProbeDisplay {
    fun isStale(s: HostStatus?, now: Long): Boolean =
        s != null && s.checkedAt > 0 && now - s.checkedAt > HostProbeRunner.STALE_MS

    /** 延迟文本：有效中位数 "123ms"；已探测但无效 "—"；未探测 ""。 */
    fun latencyText(s: HostStatus?): String {
        if (s == null || s.checkedAt == 0L) return ""
        return if (s.latencyMs != null) "${s.latencyMs}ms" else "—"
    }

    /** 方式 + 时间，例如 "直连 · 23:10"；过期时调用方变灰。 */
    fun wayAndTime(s: HostStatus?): String {
        if (s == null || s.checkedAt == 0L) return ""
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(s.checkedAt))
        return "${probeKindLabel(s.kind)} · $time"
    }

    /** 无有效延迟时的原因（给详情页/长按看）。 */
    fun reasonText(s: HostStatus?): String? = s?.reason
}
