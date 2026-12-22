package com.pocketssh.ui.terminal

import com.pocketssh.data.entity.KnownHostEntity
import com.pocketssh.ssh.HostKeyInfo

enum class ConnStatus { Idle, Connecting, Connected, Reconnecting, Disconnected }

data class HostKeyPrompt(val info: HostKeyInfo, val existing: KnownHostEntity?)
