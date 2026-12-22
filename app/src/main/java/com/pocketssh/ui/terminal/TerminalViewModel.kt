package com.pocketssh.ui.terminal

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketssh.data.crypto.SecretsStore
import com.pocketssh.data.dao.KnownHostDao
import com.pocketssh.data.entity.KnownHostEntity
import com.pocketssh.data.repo.ConnectionRepository
import com.pocketssh.ssh.HostKeyInfo
import com.pocketssh.ssh.HostKeyVerifier
import com.pocketssh.ssh.JschEngine
import com.pocketssh.ssh.SshAuth
import com.pocketssh.ssh.SshConnectConfig
import com.pocketssh.ssh.SshSessionHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory
import javax.inject.Inject

enum class ConnStatus { Idle, Connecting, Connected, Disconnected }

data class TerminalUiState(
    val title: String = "",
    val status: ConnStatus = ConnStatus.Idle,
    val error: String? = null,
    val ctrlArmed: Boolean = false,
    val altArmed: Boolean = false,
)

data class HostKeyPrompt(val info: HostKeyInfo, val existing: KnownHostEntity?)

@HiltViewModel
class TerminalViewModel @Inject constructor(
    private val repo: ConnectionRepository,
    private val knownHostDao: KnownHostDao,
    private val secretsStore: SecretsStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val connectionId: Long = savedStateHandle.get<Long>("connectionId") ?: 0L
    private val engine = JschEngine()
    private var ssh: SshSessionHandle? = null
    private var started = false
    private var ctrlArmed = false
    private var altArmed = false
    @Volatile private var pendingDecision: CompletableDeferred<Boolean>? = null

    private val _state = MutableStateFlow(TerminalUiState())
    val state: StateFlow<TerminalUiState> = _state.asStateFlow()

    private val _hostKeyPrompt = MutableStateFlow<HostKeyPrompt?>(null)
    val hostKeyPrompt: StateFlow<HostKeyPrompt?> = _hostKeyPrompt.asStateFlow()

    /** Compose-native terminal emulator (termlib / libvterm). */
    val emulator: TerminalEmulator = TerminalEmulatorFactory.create(
        initialRows = 24,
        initialCols = 80,
        defaultForeground = Color(0xFFE6EDF3),
        defaultBackground = Color(0xFF0B0F14),
        onKeyboardInput = { data -> handleKeyboardInput(data) },
        onResize = { dims -> ssh?.resize(dims.columns, dims.rows) },
    )

    private val hostKeyVerifier = HostKeyVerifier { info ->
        val existing = runBlocking { knownHostDao.find(info.host, info.port, info.keyType) }
        if (existing != null && existing.sha256Fingerprint == info.sha256Fingerprint) {
            true
        } else {
            val deferred = CompletableDeferred<Boolean>()
            pendingDecision = deferred
            _hostKeyPrompt.value = HostKeyPrompt(info, existing)
            val accepted = runBlocking { deferred.await() }
            _hostKeyPrompt.value = null
            pendingDecision = null
            if (accepted) {
                runBlocking {
                    knownHostDao.upsert(
                        KnownHostEntity(
                            host = info.host,
                            port = info.port,
                            keyType = info.keyType,
                            sha256Fingerprint = info.sha256Fingerprint,
                            addedAt = System.currentTimeMillis(),
                        )
                    )
                }
                true
            } else {
                false
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            val connection = repo.getConnection(connectionId)?.connection
            if (connection == null) {
                _state.update { it.copy(status = ConnStatus.Disconnected, error = "连接不存在") }
                return@launch
            }
            _state.update {
                it.copy(title = connection.name.ifBlank { connection.host }, status = ConnStatus.Connecting)
            }
            val password = connection.credentialAlias?.let { secretsStore.get(it) } ?: ""
            val config = SshConnectConfig(
                host = connection.host,
                port = connection.port,
                username = connection.username,
                auth = SshAuth.Password(password),
                cols = emulator.dimensions.columns,
                rows = emulator.dimensions.rows,
            )
            withContext(Dispatchers.IO) {
                try {
                    val handle = engine.open(
                        config = config,
                        verifier = hostKeyVerifier,
                        onOutput = { data -> emulator.writeInput(data) },
                        onDisconnected = { t ->
                            _state.update {
                                it.copy(
                                    status = ConnStatus.Disconnected,
                                    error = t?.message ?: it.error,
                                )
                            }
                        },
                    )
                    ssh = handle
                    _state.update { it.copy(status = ConnStatus.Connected) }
                    if (connection.postLoginCommand.isNotBlank()) {
                        handle.write((connection.postLoginCommand + "\r").toByteArray())
                    }
                } catch (e: Throwable) {
                    _state.update {
                        it.copy(
                            status = ConnStatus.Disconnected,
                            error = e.message ?: e.javaClass.simpleName,
                        )
                    }
                }
            }
        }
    }

    fun answerHostKey(accept: Boolean) {
        pendingDecision?.complete(accept)
    }

    fun toggleCtrl() {
        ctrlArmed = !ctrlArmed
        _state.update { it.copy(ctrlArmed = ctrlArmed) }
    }

    fun toggleAlt() {
        altArmed = !altArmed
        _state.update { it.copy(altArmed = altArmed) }
    }

    /** Send a raw escape sequence (from the keyboard bar / arrow keys). */
    fun sendSpecial(sequence: String) {
        ssh?.write(sequence.toByteArray(Charsets.UTF_8))
    }

    private fun handleKeyboardInput(data: ByteArray) {
        var bytes = data
        if (ctrlArmed) {
            bytes = applyCtrl(bytes)
            ctrlArmed = false
            _state.update { it.copy(ctrlArmed = false) }
        }
        if (altArmed) {
            bytes = byteArrayOf(0x1B) + bytes
            altArmed = false
            _state.update { it.copy(altArmed = false) }
        }
        ssh?.write(bytes)
    }

    private fun applyCtrl(data: ByteArray): ByteArray = ByteArray(data.size) { i ->
        val b = data[i].toInt()
        when (b) {
            in 'a'.code..'z'.code -> (b - 'a'.code + 1).toByte()
            in 'A'.code..'Z'.code -> (b - 'A'.code + 1).toByte()
            ' '.code -> 0
            else -> data[i]
        }
    }

    override fun onCleared() {
        ssh?.close()
        ssh = null
        emulator.close()
        super.onCleared()
    }
}
