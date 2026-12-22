package com.yuy.ssh.ui.terminal

import com.yuy.ssh.data.entity.KnownHostEntity
import com.yuy.ssh.ssh.HostKeyInfo

enum class ConnStatus { Idle, Connecting, Connected, Reconnecting, Disconnected }

data class HostKeyPrompt(val info: HostKeyInfo, val existing: KnownHostEntity?)

/** Ordering helper for the terminal keyboard bar (custom order + unknown keys appended). */
object TerminalKeyOrder {
    fun reorder(defaultOrder: List<String>, custom: List<String>): List<String> {
        if (custom.isEmpty()) return defaultOrder
        val known = custom.filter { it in defaultOrder }
        return known + defaultOrder.filter { it !in known }
    }
}

/** Pure countdown helper for the reconnect banner (seconds remaining, ceiling). */
object RetryCountdown {
    fun secondsUntil(targetMs: Long?, now: Long): Int {
        if (targetMs == null) return 0
        return (((targetMs - now) + 999) / 1000).toInt().coerceAtLeast(0)
    }
}
