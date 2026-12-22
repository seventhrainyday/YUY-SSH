package com.yuy.ssh.ui.terminal

import com.yuy.ssh.data.entity.KnownHostEntity
import com.yuy.ssh.ssh.HostKeyInfo

enum class ConnStatus { Idle, Connecting, Connected, Reconnecting, Disconnected }

data class HostKeyPrompt(val info: HostKeyInfo, val existing: KnownHostEntity?)

/** Pure countdown helper for the reconnect banner (seconds remaining, ceiling). */
object RetryCountdown {
    fun secondsUntil(targetMs: Long?, now: Long): Int {
        if (targetMs == null) return 0
        return (((targetMs - now) + 999) / 1000).toInt().coerceAtLeast(0)
    }
}
