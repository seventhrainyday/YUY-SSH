package com.yuy.ssh.ui

import kotlinx.coroutines.flow.MutableStateFlow

/** One-shot navigation request from a notification tap (consumed by YuySshApp). */
object PendingNav {
    /** 5D: launcher shortcut -> open the terminal for this host directly. */
    val openTerminalId = MutableStateFlow<Long?>(null)
    val openHostId = MutableStateFlow<Long?>(null)
}
