package com.yuy.ssh.session

import androidx.compose.ui.graphics.toArgb
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.dao.AuthDao
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.dao.KnownHostDao
import com.yuy.ssh.data.entity.AuthMethod
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.ForwardType
import com.yuy.ssh.data.entity.KnownHostEntity
import com.yuy.ssh.data.entity.ProxyType
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.service.SessionService
import com.yuy.ssh.ssh.HostKeyVerifier
import com.yuy.ssh.ssh.JschEngine
import com.yuy.ssh.ssh.ProxyKind
import com.yuy.ssh.ssh.SshAuth
import com.yuy.ssh.ssh.SshConnectConfig
import com.yuy.ssh.ssh.SshJumpHop
import com.yuy.ssh.ssh.SshProxyConfig
import com.yuy.ssh.ssh.SshSessionHandle
import com.yuy.ssh.ui.snippets.SnippetUtils
import com.yuy.ssh.ui.terminal.ConnStatus
import com.yuy.ssh.ui.terminal.HostKeyPrompt
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-scoped owner of live SSH sessions (one tab per connection). Lives outside
 * any ViewModel so sessions survive screen changes and can run in a foreground
 * service. Handles connect, host-key TOFU, auto-reconnect and keyboard modifiers.
 */
@Singleton
class SessionManager @Inject constructor(
    private val repo: ConnectionRepository,
    private val portForwardRepository: PortForwardRepository,
    private val snippetRepository: SnippetRepository,
    private val appSettings: AppSettings,
    private val knownHostDao: KnownHostDao,
    private val authDao: AuthDao,
    private val identityDao: IdentityDao,
    private val secretsStore: SecretsStore,
    @ApplicationContext private val context: Context,
) {
    data class SessionUi(
        val id: String,
        val connectionId: Long,
        val title: String,
        val status: ConnStatus,
        val error: String? = null,
        val ctrlArmed: Boolean = false,
        val altArmed: Boolean = false,
        val retryCount: Int = 0,
        val retryAtMs: Long? = null,
    )

    private class LiveSession(
        val id: String,
        val connectionId: Long,
        val emulator: TerminalEmulator,
    @Volatile var logBuffer: StringBuilder? = null,
        val seq: Int = 1,
    ) {
        @Volatile var title: String = ""
        @Volatile var handle: SshSessionHandle? = null
        @Volatile var status: ConnStatus = ConnStatus.Connecting
        @Volatile var error: String? = null
        @Volatile var userClosed: Boolean = false
        @Volatile var ctrlArmed: Boolean = false
        @Volatile var altArmed: Boolean = false
        @Volatile var disconnectSignal: CompletableDeferred<Unit>? = null
        var retryCount: Int = 0
        @Volatile var retryAtMs: Long? = null
        @Volatile var retrySignal: CompletableDeferred<Unit>? = null
        @Volatile var cancelRetry: Boolean = false
        @Volatile var redial: Boolean = false
        @Volatile var loopActive: Boolean = false
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sessionSeq: Int = 0
    private val engine = JschEngine()
    private val lock = Any()
    private val live = LinkedHashMap<String, LiveSession>()

    private val _sessions = MutableStateFlow<List<SessionUi>>(emptyList())
    val sessions: StateFlow<List<SessionUi>> = _sessions.asStateFlow()

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private val _hostKeyPrompt = MutableStateFlow<HostKeyPrompt?>(null)
    val hostKeyPrompt: StateFlow<HostKeyPrompt?> = _hostKeyPrompt.asStateFlow()
    @Volatile private var pendingDecision: CompletableDeferred<Boolean>? = null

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

    // ---- public API ----

    /** Activates an existing session for the connection, or opens a new one. */
    fun openOrActivate(connectionId: Long) {
        val existing = synchronized(lock) { live.values.firstOrNull { it.connectionId == connectionId } }
        if (existing != null) {
            _activeId.value = existing.id
            return
        }
        openNew(connectionId)
    }

    /**
     * Always opens a NEW, independent session for [connectionId] (multi-session per host).
     * Session ids are unique instance ids ("c<connectionId>#<seq>"); each has its own
     * reconnect loop, so reconnecting/closing one does not affect the others.
     */
    fun openNew(connectionId: Long): String {
        val seq = synchronized(lock) { live.values.count { it.connectionId == connectionId } + 1 }
        val id = "c$connectionId#$seq#${sessionSeq++}"
        val ref = AtomicReference<LiveSession?>()
        val theme = com.yuy.ssh.ui.theme.TerminalThemes.byId(appSettings.terminalThemeId.value)
        val emulator = TerminalEmulatorFactory.create(
            initialRows = 24,
            initialCols = 80,
            defaultForeground = theme.foreground,
            defaultBackground = theme.background,
            onKeyboardInput = { data -> ref.get()?.let { handleKeyboard(it, data) } },
            onResize = { dims -> ref.get()?.let { scheduleResize(it, dims.columns, dims.rows) } },
            onClipboardCopy = { text ->
                // 5D OSC 52: only when the user explicitly allowed it (default off)
                if (appSettings.osc52Enabled.value) writeClipboard(text)
            },
        )
        emulator.setCursorOverride(appSettings.terminalCursorStyle.value, appSettings.terminalCursorBlink.value)
        emulator.boldAsBright = appSettings.terminalBoldBright.value
        runCatching {
            val alpha = appSettings.effectiveTerminalBgAlpha()
            val bg = if (alpha >= 0.999f) theme.background else theme.background.copy(alpha = alpha)
            emulator.applyColorScheme(
                com.yuy.ssh.ui.theme.TerminalThemes.ansiArgb(theme),
                theme.foreground.toArgb(),
                bg.toArgb(),
            )
        }
        val session = LiveSession(id = id, connectionId = connectionId, emulator = emulator, seq = seq)
        ref.set(session)
        synchronized(lock) { live[id] = session }
        _activeId.value = id
        publish()
        updateService()
        scope.launch { runSessionLoop(session) }
        return id
    }

    fun setActive(id: String) { _activeId.value = id }

    fun closeSession(id: String) {
        val session = synchronized(lock) { live.remove(id) }
        if (session != null) {
            session.userClosed = true
            session.disconnectSignal?.complete(Unit)
            session.handle?.close()
            session.handle = null
            runCatching { session.emulator.close() }
        }
        if (_activeId.value == id) {
            _activeId.value = synchronized(lock) { live.keys.lastOrNull() }
        }
        publish()
        updateService()
    }

    fun emulatorFor(id: String): TerminalEmulator? = synchronized(lock) { live[id] }?.emulator

    /**
     * A live SSH session handle for a connection (null if no session is connected).
     * Port forwarding / host stats use a connection's session (any one of them).
     */
    fun handleFor(connectionId: Long): SshSessionHandle? =
        synchronized(lock) { live.values.firstOrNull { it.connectionId == connectionId } }?.handle

    fun toggleCtrl(id: String) {
        val s = synchronized(lock) { live[id] } ?: return
        s.ctrlArmed = !s.ctrlArmed
        publish()
    }

    fun toggleAlt(id: String) {
        val s = synchronized(lock) { live[id] } ?: return
        s.altArmed = !s.altArmed
        publish()
    }

    fun sendSpecial(id: String, sequence: String) {
        synchronized(lock) { live[id] }?.let { enqueueWrite(it, sequence.toByteArray(Charsets.UTF_8)) }
    }

    /**
     * All SSH writes go through one background thread: IME commitText lands on the main
     * thread, and JSch's outputStream.write throws NetworkOnMainThreadException there.
     * The single executor also keeps keystroke order.
     */
    private val writeExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "yuy-ssh-write").apply { isDaemon = true }
    }

    private fun enqueueWrite(session: LiveSession, data: ByteArray) {
        writeExecutor.execute { session.handle?.write(data) }
    }

    fun answerHostKey(accept: Boolean) {
        pendingDecision?.complete(accept)
    }

    /** Apply a terminal theme to EVERY live session (not just the active tab). */
    fun applyTerminalTheme(themeId: String) {
        applySchemeToAll(com.yuy.ssh.ui.theme.TerminalThemes.byId(themeId))
    }

    /** Applies theme + current background translucency to every live session. */
    private fun applySchemeToAll(theme: com.yuy.ssh.ui.theme.TerminalTheme) {
        val alpha = appSettings.effectiveTerminalBgAlpha()
        val bg = if (alpha >= 0.999f) theme.background else theme.background.copy(alpha = alpha)
        val ansi = com.yuy.ssh.ui.theme.TerminalThemes.ansiArgb(theme)
        val fg = theme.foreground.toArgb()
        val bgArgb = bg.toArgb()
        val list = synchronized(lock) { live.values.toList() }
        for (s in list) runCatching { s.emulator.applyColorScheme(ansi, fg, bgArgb) }
    }

    /** Re-applies the current terminal theme with the current background opacity. */
    fun applyTerminalBgOpacity() {
        applySchemeToAll(com.yuy.ssh.ui.theme.TerminalThemes.byId(appSettings.terminalThemeId.value))
    }

    /** 5D: start recording plain-text output for a session (default off, per session). */
    fun startLogging(id: String): Boolean {
        val s = synchronized(lock) { live[id] } ?: return false
        s.logBuffer = StringBuilder().also { it.append("# YUY-SSH session log\n") }
        _recording.value = _recording.value + id
        return true
    }

    fun isLogging(id: String): Boolean = synchronized(lock) { live[id]?.logBuffer != null }

    /** Stops recording and returns the captured plain text (ANSI stripped). */
    fun stopLogging(id: String): String? {
        val s = synchronized(lock) { live[id] } ?: return null
        val text = s.logBuffer?.let { buf -> synchronized(buf) { buf.toString() } }
        s.logBuffer = null
        _recording.value = _recording.value - id
        return text
    }

    private val _recording = MutableStateFlow<Set<String>>(emptySet())
    val recording: StateFlow<Set<String>> = _recording.asStateFlow()

    /** Removes CSI / OSC / 2-char ESC sequences from terminal output. */
    private fun stripAnsi(raw: String): String {
        var t = raw.replace(Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]"), "")
        t = t.replace(Regex("\u001B\\][^\u0007\u001B]*(\u0007|\u001B\\\\)"), "")
        t = t.replace(Regex("\u001B[@-Z\\\\^_`a-z{|}~]"), "")
        t = t.replace("\r\n", "\n").replace("\r", "\n")
        t = t.replace(Regex("\u0008+"), "")
        return t
    }

    /** 5D OSC 52: writes remote-provided text into the system clipboard. */
    private fun writeClipboard(text: String) {
        runCatching {
            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("ssh", text))
        }
    }

    /** 5C: bold-as-bright toggle for every live session. */
    fun applyBoldBright(v: Boolean) {
        val list = synchronized(lock) { live.values.toList() }
        for (s in list) runCatching { s.emulator.boldAsBright = v }
    }

    /** 5C: apply cursor shape/blink preference to every live session. */
    fun applyCursorOverride(style: String, blink: Boolean) {
        val list = synchronized(lock) { live.values.toList() }
        for (s in list) runCatching { s.emulator.setCursorOverride(style, blink) }
    }

    /** Skip the reconnect wait and retry immediately; also re-dials a live session. */
    fun reconnectNow(id: String) {
        val s = synchronized(lock) { live[id] } ?: return
        s.cancelRetry = false
        if (!s.loopActive) {
            s.retryCount = 0
            s.userClosed = false
            scope.launch { runSessionLoop(s) }
            return
        }
        when (s.status) {
            ConnStatus.Connected -> {
                s.redial = true
                s.disconnectSignal?.complete(Unit)
            }
            ConnStatus.Reconnecting, ConnStatus.Connecting -> s.retrySignal?.complete(Unit)
            else -> {}
        }
    }

    /** Stop automatic reconnect; keeps the tab (can be manually reconnected later). */
    fun cancelReconnect(id: String) {
        val s = synchronized(lock) { live[id] } ?: return
        s.cancelRetry = true
        s.retrySignal?.complete(Unit)
    }

    // ---- internals ----

    private fun publish() {
        val list = synchronized(lock) {
            val counts = live.values.groupBy { it.connectionId }.mapValues { it.value.size }
            live.values.map {
                SessionUi(
                    id = it.id,
                    connectionId = it.connectionId,
                    title = it.title.ifBlank { "会话 ${it.connectionId}" } +
                        if ((counts[it.connectionId] ?: 1) > 1) " (${it.seq})" else "",
                    status = it.status,
                    error = it.error,
                    ctrlArmed = it.ctrlArmed,
                    altArmed = it.altArmed,
                    retryCount = it.retryCount,
                    retryAtMs = it.retryAtMs,
                )
            }
        }
        _sessions.value = list
    }

    private fun updateService() {
        val hasAny = synchronized(lock) { live.isNotEmpty() }
        val intent = Intent(context, SessionService::class.java)
        if (hasAny) {
            ContextCompat.startForegroundService(context, intent)
        } else {
            context.stopService(intent)
        }
    }

    private suspend fun runSessionLoop(session: LiveSession) {
        val connection = repo.getConnection(session.connectionId)?.connection
        if (connection == null) {
            session.status = ConnStatus.Disconnected
            session.error = "连接不存在"
            publish()
            return
        }
        session.title = connection.name.ifBlank { connection.host }
        session.loopActive = true
        var attempt = 0

        while (!session.userClosed) {
            // Reconnect: wipe the previous screen so a new login's MOTD/prompt does not
            // stack on top of the old one (each reconnect would otherwise add another MOTD).
            if (attempt > 0) runCatching {
                session.emulator.clearScreen()
                session.emulator.writeInput("\u001B[3J".toByteArray()) // erase scrollback (ED 3)
            }
            attempt++
            session.status = if (session.retryCount == 0) ConnStatus.Connecting else ConnStatus.Reconnecting
            session.error = null
            publish()

            val signal = CompletableDeferred<Unit>()
            session.disconnectSignal = signal
            val config = buildConnectConfig(connection, session)
            try {
                val handle = withContext(Dispatchers.IO) {
                    engine.open(
                        config = config,
                        verifier = hostKeyVerifier,
                        onOutput = { data ->
                            session.emulator.writeInput(data)
                            session.logBuffer?.let { buf -> synchronized(buf) { buf.append(stripAnsi(String(data, Charsets.UTF_8))) } }
                        },
                        onDisconnected = { _ -> signal.complete(Unit) },
                    )
                }
                session.handle = handle
                session.status = ConnStatus.Connected
                session.retryCount = 0
                publish()
                if (connection.postLoginCommand.isNotBlank()) {
                    enqueueWrite(session, (connection.postLoginCommand + "\r").toByteArray())
                }
                scheduleAutoSnippets(session, handle, connection)
                startAutoForwards(connection.id, handle)
                signal.await()
                session.handle = null
            } catch (e: Throwable) {
                session.error = e.message ?: e.javaClass.simpleName
                session.handle = null
                publish()
            }

            if (session.userClosed) break
            if (session.redial) {
                session.redial = false
                session.retryCount = 0
                continue
            }
            session.retryCount++
            if (session.retryCount > MAX_RETRIES) {
                session.status = ConnStatus.Disconnected
                publish()
                break
            }
            session.status = ConnStatus.Reconnecting
            val waitMs = RETRY_DELAY_MS * session.retryCount
            session.retryAtMs = System.currentTimeMillis() + waitMs
            publish()
            val wake = CompletableDeferred<Unit>()
            session.retrySignal = wake
            withTimeoutOrNull(waitMs) { wake.await() }
            session.retrySignal = null
            session.retryAtMs = null
            if (session.cancelRetry) {
                session.cancelRetry = false
                session.status = ConnStatus.Disconnected
                session.error = "已取消重连"
                publish()
                break
            }
        }
        session.loopActive = false
        session.retryAtMs = null
    }

    /**
     * Sends snippets marked "auto-run after login" once the shell is ready.
     * Order: connection "post-login command" first (above), then auto snippets by list order.
     * Safety: snippets with {{placeholders}} or dangerous commands are skipped; the same
     * command as postLoginCommand is skipped (no duplicate).
     */
    private fun scheduleAutoSnippets(session: LiveSession, handle: SshSessionHandle, connection: ConnectionEntity) {
        if (!connection.autoRunSnippets) return
        scope.launch {
            delay(600)
            val all = runCatching { snippetRepository.observeAll().first() }.getOrNull() ?: return@launch
            val candidates = all
                .filter { it.autoRun }
                .filter { SnippetUtils.autoRunEligible(it.command, connection.postLoginCommand) }
            for (sn in candidates) {
                if (session.handle !== handle) break
                enqueueWrite(session, (sn.command + "\r").toByteArray())
                delay(400)
            }
        }
    }

    private val resizeJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()

    /**
     * Debounce terminal resizes: while the IME animates, the terminal view reports many
     * intermediate sizes; only the last stable one is sent as an SSH window-change.
     */
    private fun scheduleResize(session: LiveSession, cols: Int, rows: Int) {
        if (cols <= 0 || rows <= 0) return
        resizeJobs[session.id]?.cancel()
        resizeJobs[session.id] = scope.launch {
            delay(350)
            session.handle?.resize(cols, rows)
        }
    }

    private suspend fun startAutoForwards(connectionId: Long, handle: SshSessionHandle) {
        runCatching {
            for (f in portForwardRepository.autoStartFor(connectionId)) {
                runCatching {
                    when (f.type) {
                        ForwardType.LOCAL ->
                            handle.startLocalForward(f.bindHost, f.bindPort, f.destHost, f.destPort)
                        ForwardType.REMOTE ->
                            handle.startRemoteForward(f.bindHost, f.bindPort, f.destHost, f.destPort)
                        ForwardType.DYNAMIC ->
                            handle.startDynamicForward(f.bindHost, f.bindPort)
                    }
                }
            }
        }
    }

    private suspend fun buildConnectConfig(connection: ConnectionEntity, session: LiveSession): SshConnectConfig {
        val secret = connection.credentialAlias?.let { secretsStore.get(it) }
        val proxy = connection.proxyId?.let { loadProxyConfig(it) }
        val jumps = repo.getJumpIds(connection.id).mapNotNull { loadHop(it) }
        // 6A 认证中心：主机选了"身份"时，用户名/认证方式都以身份为准（改身份一处、全主机生效）
        val identity = connection.authIdentityId?.let { authDao.getIdentity(it) }
        var username = connection.username
        var auth = authFor(connection.authType, secret)
        if (identity != null) {
            if (identity.username.isNotBlank()) username = identity.username
            auth = when (identity.method) {
                AuthMethod.PASSWORD -> {
                    val pwAlias = identity.passwordId?.let { authDao.getPassword(it) }?.secretAlias
                    SshAuth.Password(pwAlias?.let { secretsStore.get(it) } ?: "")
                }
                AuthMethod.KEY -> {
                    val key = identity.keyId?.let { identityDao.getById(it) }
                    SshAuth.PrivateKey(
                        pem = key?.secretAlias?.let { secretsStore.get(it) } ?: "",
                        passphrase = key?.passphraseAlias?.let { secretsStore.get(it) },
                    )
                }
                AuthMethod.CERT -> {
                    // 6B: 证书认证 — 证书行随私钥一起交给 JSch（服务器按 CA 校验证书）
                    val cert = identity.certId?.let { authDao.getCertificate(it) }
                    val key = cert?.keyId?.let { identityDao.getById(it) }
                    SshAuth.PrivateKey(
                        pem = key?.secretAlias?.let { secretsStore.get(it) } ?: "",
                        passphrase = key?.passphraseAlias?.let { secretsStore.get(it) },
                        cert = cert?.certPublicKey,
                    )
                }
            }
        }
        return SshConnectConfig(
            host = connection.host,
            port = connection.port,
            username = username,
            auth = auth,
            cols = session.emulator.dimensions.columns,
            rows = session.emulator.dimensions.rows,
            proxy = proxy,
            jumpChain = jumps,
            agentForwarding = connection.agentForwarding,
        )
    }

    private fun authFor(authType: AuthType, secret: String?): SshAuth = when (authType) {
        AuthType.PASSWORD -> SshAuth.Password(secret ?: "")
        AuthType.PRIVATE_KEY -> SshAuth.PrivateKey(secret ?: "")
        AuthType.KEYBOARD_INTERACTIVE -> SshAuth.KeyboardInteractive(secret)
        AuthType.NONE -> SshAuth.None
    }

    private suspend fun loadProxyConfig(proxyId: Long): SshProxyConfig? {
        val proxy = repo.getProxy(proxyId) ?: return null
        val password = proxy.passwordAlias?.let { secretsStore.get(it) }
        return SshProxyConfig(
            kind = if (proxy.type == ProxyType.SOCKS5) ProxyKind.SOCKS5 else ProxyKind.HTTP,
            host = proxy.host,
            port = proxy.port,
            username = proxy.username.takeIf { it.isNotEmpty() },
            password = password,
        )
    }

    private suspend fun loadHop(jumpId: Long): SshJumpHop? {
        val c = repo.getConnection(jumpId)?.connection ?: return null
        val secret = c.credentialAlias?.let { secretsStore.get(it) }
        return SshJumpHop(
            host = c.host,
            port = c.port,
            username = c.username,
            auth = authFor(c.authType, secret),
            proxy = c.proxyId?.let { loadProxyConfig(it) },
        )
    }

    private fun handleKeyboard(session: LiveSession, data: ByteArray) {
        var bytes = data
        if (session.ctrlArmed) {
            bytes = applyCtrl(bytes)
            session.ctrlArmed = false
            publish()
        }
        if (session.altArmed) {
            bytes = byteArrayOf(0x1B) + bytes
            session.altArmed = false
            publish()
        }
        enqueueWrite(session, bytes)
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

    private companion object {
        const val MAX_RETRIES = 3
        const val RETRY_DELAY_MS = 2_000L
    }
}
