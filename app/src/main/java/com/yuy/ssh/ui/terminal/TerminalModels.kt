package com.yuy.ssh.ui.terminal

import com.yuy.ssh.data.entity.KnownHostEntity
import com.yuy.ssh.ssh.HostKeyInfo

enum class ConnStatus { Idle, Connecting, Connected, Reconnecting, Disconnected }

data class HostKeyPrompt(val info: HostKeyInfo, val existing: KnownHostEntity?)
