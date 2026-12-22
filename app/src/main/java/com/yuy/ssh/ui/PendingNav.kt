package com.yuy.ssh.ui

import kotlinx.coroutines.flow.MutableStateFlow

/** One-shot navigation request from a notification tap (consumed by YuySshApp). */
object PendingNav {
    val openHostId = MutableStateFlow<Long?>(null)
}
