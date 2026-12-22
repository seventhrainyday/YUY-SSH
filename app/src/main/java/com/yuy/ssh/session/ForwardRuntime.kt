package com.yuy.ssh.session

import com.yuy.ssh.data.entity.ForwardType
import com.yuy.ssh.data.entity.PortForwardEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks the runtime state of port-forward rules (running / stopped / failed reason).
 * Forwards are started on the live SSH session handle of their connection.
 */
@Singleton
class ForwardRuntime @Inject constructor(
    private val sessions: SessionManager,
) {
    data class State(val running: Boolean = false, val error: String? = null, val actualPort: Int? = null)

    private val _states = MutableStateFlow<Map<Long, State>>(emptyMap())
    val states: StateFlow<Map<Long, State>> = _states.asStateFlow()

    fun toggle(f: PortForwardEntity) {
        if (_states.value[f.id]?.running == true) stop(f) else start(f)
    }

    fun start(f: PortForwardEntity) {
        val handle = sessions.handleFor(f.connectionId)
        if (handle == null) {
            set(f.id, State(running = false, error = "未连接：请先打开该主机的终端会话"))
            return
        }
        try {
            val port = when (f.type) {
                ForwardType.LOCAL -> handle.startLocalForward(f.bindHost, f.bindPort, f.destHost, f.destPort)
                ForwardType.REMOTE -> handle.startRemoteForward(f.bindHost, f.bindPort, f.destHost, f.destPort)
                ForwardType.DYNAMIC -> handle.startDynamicForward(f.bindHost, f.bindPort)
            }
            set(f.id, State(running = true, error = null, actualPort = port))
        } catch (e: Throwable) {
            set(f.id, State(running = false, error = e.message ?: e.javaClass.simpleName))
        }
    }

    fun stop(f: PortForwardEntity) {
        val handle = sessions.handleFor(f.connectionId)
        if (handle != null) {
            runCatching {
                when (f.type) {
                    ForwardType.REMOTE -> handle.stopRemoteForward(f.bindHost, f.bindPort)
                    else -> handle.stopLocalForward(f.bindHost, f.bindPort)
                }
            }
        }
        set(f.id, State(running = false, error = null, actualPort = null))
    }

    fun forget(id: Long) = _states.update { it - id }

    private fun set(id: Long, st: State) = _states.update { it + (id to st) }
}
