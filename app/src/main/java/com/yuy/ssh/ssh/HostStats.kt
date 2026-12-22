package com.yuy.ssh.ssh

import java.util.Locale
import java.util.concurrent.TimeUnit

/** Lightweight host status gathered via a dedicated `exec` channel. */
data class HostStats(
    val os: String = "",
    val uptimeSeconds: Long? = null,
    val loadAvg: String = "",
    val cpuModel: String = "",
    val cpuCores: Int? = null,
    val memTotalKb: Long? = null,
    val memAvailableKb: Long? = null,
    val diskTotalKb: Long? = null,
    val diskUsedKb: Long? = null,
) {
    val memUsedKb: Long?
        get() = if (memTotalKb != null && memAvailableKb != null) {
            (memTotalKb - memAvailableKb).coerceAtLeast(0)
        } else null

    companion object {
        /** One POSIX-sh command, compatible with Debian OpenSSH and Alpine/BusyBox. */
        val COMMAND: String = listOf(
            "echo __OS \$(uname -srm 2>/dev/null)",
            "echo __UPTIME \$(cut -d' ' -f1 /proc/uptime 2>/dev/null)",
            "echo __LOAD \$(cat /proc/loadavg 2>/dev/null)",
            "echo __CPU \$(grep 'model name' /proc/cpuinfo 2>/dev/null | head -n1 | cut -d: -f2- | sed 's/^ *//')",
            "echo __CORES \$(grep -c '^processor' /proc/cpuinfo 2>/dev/null)",
            "echo __MEMTOTAL \$(grep MemTotal /proc/meminfo 2>/dev/null | head -n1 | awk '{print \$2}')",
            "echo __MEMAVAIL \$(grep MemAvailable /proc/meminfo 2>/dev/null | head -n1 | awk '{print \$2}')",
            "echo __DISK \$(df -Pk / 2>/dev/null | tail -n1 | awk '{print \$2\" \"\$3}')",
        ).joinToString("; ")

        fun parse(output: String): HostStats {
            var os = ""
            var uptime: Long? = null
            var load = ""
            var cpu = ""
            var cores: Int? = null
            var memTotal: Long? = null
            var memAvail: Long? = null
            var diskTotal: Long? = null
            var diskUsed: Long? = null

            for (raw in output.lineSequence()) {
                val t = raw.trim()
                when {
                    t.startsWith("__OS ") -> os = t.removePrefix("__OS ").trim()
                    t.startsWith("__UPTIME ") -> uptime = t.removePrefix("__UPTIME ").trim().toDoubleOrNull()?.toLong()
                    t.startsWith("__LOAD ") -> load = t.removePrefix("__LOAD ").trim()
                    t.startsWith("__CPU ") -> cpu = t.removePrefix("__CPU ").trim()
                    t.startsWith("__CORES ") -> cores = t.removePrefix("__CORES ").trim().toIntOrNull()
                    t.startsWith("__MEMTOTAL ") -> memTotal = t.removePrefix("__MEMTOTAL ").trim().toLongOrNull()
                    t.startsWith("__MEMAVAIL ") -> memAvail = t.removePrefix("__MEMAVAIL ").trim().toLongOrNull()
                    t.startsWith("__DISK ") -> {
                        val parts = t.removePrefix("__DISK ").trim().split(Regex("\\s+"))
                        if (parts.size >= 2) {
                            diskTotal = parts[0].toLongOrNull()
                            diskUsed = parts[1].toLongOrNull()
                        }
                    }
                }
            }
            return HostStats(
                os = os,
                uptimeSeconds = uptime,
                loadAvg = load,
                cpuModel = cpu,
                cpuCores = cores,
                memTotalKb = memTotal,
                memAvailableKb = memAvail,
                diskTotalKb = diskTotal,
                diskUsedKb = diskUsed,
            )
        }

        fun humanKb(kb: Long?): String {
            if (kb == null) return "—"
            return when {
                kb >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f TB", kb / 1024.0 / 1024 / 1024)
                kb >= 1024L * 1024 -> String.format(Locale.US, "%.1f GB", kb / 1024.0 / 1024)
                kb >= 1024 -> String.format(Locale.US, "%.1f MB", kb / 1024.0)
                else -> "$kb KB"
            }
        }

        fun formatUptime(seconds: Long): String {
            val d = TimeUnit.SECONDS.toDays(seconds)
            val h = TimeUnit.SECONDS.toHours(seconds) % 24
            val m = TimeUnit.SECONDS.toMinutes(seconds) % 60
            return when {
                d > 0 -> "${d}天 ${h}小时"
                h > 0 -> "${h}小时 ${m}分"
                else -> "${m}分"
            }
        }

        fun toMarkdown(name: String, user: String, host: String, port: Int, s: HostStats, now: Long = System.currentTimeMillis()): String {
            val date = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault())
                .toLocalDateTime().toString().replace('T', ' ').take(19)
            val mu = s.memUsedKb
            val mt = s.memTotalKb
            val memPct = if (mt != null && mt > 0 && mu != null) (mu * 100 / mt) else null
            val du = s.diskUsedKb
            val dt = s.diskTotalKb
            val diskPct = if (dt != null && dt > 0 && du != null) (du * 100 / dt) else null
            return buildString {
                appendLine("## YUY-SSH 主机诊断")
                appendLine("- 主机：$name（$user@$host:$port）")
                appendLine("- 时间：$date")
                appendLine("- OS：${s.os.ifBlank { "—" }}")
                appendLine("- CPU：${s.cpuModel.ifBlank { "—" }}（${s.cpuCores ?: "?"} 核）")
                appendLine("- 负载：${s.loadAvg.ifBlank { "—" }}")
                appendLine("- 内存：${humanKb(s.memUsedKb)} / ${humanKb(s.memTotalKb)}${memPct?.let { "（$it%）" } ?: ""}")
                appendLine("- 磁盘：${humanKb(s.diskUsedKb)} / ${humanKb(s.diskTotalKb)}${diskPct?.let { "（$it%）" } ?: ""}")
                append("- 运行时长：${s.uptimeSeconds?.let { formatUptime(it) } ?: "—"}")
            }
        }
    }
}
