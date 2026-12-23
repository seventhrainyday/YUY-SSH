package com.yuy.ssh.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Proxy
import com.jcraft.jsch.ProxyHTTP
import com.jcraft.jsch.ProxySOCKS5
import com.jcraft.jsch.Session
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo

/**
 * Pure-JVM SSH engine built on mwiede/jsch (BSD-style). No Android imports, so it
 * is unit-testable on the JVM and reusable from a foreground service.
 *
 * Supports password / private-key (Ed25519/RSA/ECDSA) / keyboard-interactive auth,
 * SOCKS5/HTTP proxies, and multi-hop ProxyJump (each hop tunnelled through a
 * `direct-tcpip` channel on the previous hop).
 */
class JschEngine {

    fun open(
        config: SshConnectConfig,
        verifier: HostKeyVerifier,
        onOutput: (ByteArray) -> Unit,
        onDisconnected: (Throwable?) -> Unit,
    ): SshSessionHandle {
        SshCrypto.ensureProvider()
        val jsch = JSch()
        if (config.agentForwarding) {
            // 6C: JSch 在 applyConfigChannel 里从 JSch 级 ConfigRepository 读 ForwardAgent（session.setConfig 不生效）；
            // 打开 shell 通道时会发 auth-agent-req@openssh.com，ChannelAgentForwarding 用本会话已加载的密钥签名。
            jsch.configRepository = com.jcraft.jsch.OpenSSHConfig.parse("Host *\n  ForwardAgent yes\n")
        }
        val sessions = mutableListOf<Session>()

        var previous: Session? = null
        try {
            for (hop in config.jumpChain) {
                val s = connectLevel(
                    jsch = jsch,
                    host = hop.host,
                    port = hop.port,
                    username = hop.username,
                    auth = hop.auth,
                    proxyConfig = if (previous == null) hop.proxy else null,
                    previous = previous,
                    verifier = verifier,
                    config = config,
                )
                sessions.add(s)
                previous = s
            }

            val session = connectLevel(
                jsch = jsch,
                host = config.host,
                port = config.port,
                username = config.username,
                auth = config.auth,
                proxyConfig = if (previous == null) config.proxy else null,
                previous = previous,
                verifier = verifier,
                config = config,
            )
            sessions.add(session)

            val channel = session.openChannel("shell") as ChannelShell
            channel.setPty(true)
            channel.setPtyType(config.termType)
            channel.setPtySize(config.cols, config.rows, 0, 0)
            val inputStream = channel.inputStream
            val outputStream = channel.outputStream
            channel.connect(config.connectTimeoutMs)

            val reader = Thread {
                val buf = ByteArray(8192)
                try {
                    while (true) {
                        val n = inputStream.read(buf)
                        if (n < 0) break
                        if (n > 0) onOutput(buf.copyOf(n))
                    }
                    onDisconnected(null)
                } catch (e: Exception) {
                    onDisconnected(e)
                }
            }.apply {
                isDaemon = true
                name = "ssh-reader-${config.host}"
                start()
            }

            val dynamicServers = mutableListOf<Socks5Server>()

            return object : SshSessionHandle {
                override val connected: Boolean
                    get() = session.isConnected && channel.isConnected

                override fun write(data: ByteArray) {
                    try {
                        outputStream.write(data)
                        outputStream.flush()
                    } catch (e: Exception) {
                        android.util.Log.w("SshWrite", "write failed: $e")
                    }
                }

                override fun resize(cols: Int, rows: Int) {
                    try {
                        channel.setPtySize(cols, rows, 0, 0)
                    } catch (_: Exception) {
                    }
                }

                override fun startLocalForward(
                    bindHost: String, bindPort: Int, destHost: String, destPort: Int,
                ): Int = session.setPortForwardingL(bindHost, bindPort, destHost, destPort)

                override fun startRemoteForward(
                    bindHost: String, bindPort: Int, destHost: String, destPort: Int,
                ): Int {
                    session.setPortForwardingR(bindHost, bindPort, destHost, destPort)
                    return bindPort
                }

                override fun startDynamicForward(bindHost: String, bindPort: Int): Int {
                    val server = Socks5Server(bindHost, bindPort) { host, port ->
                        val ch = session.openChannel("direct-tcpip") as ChannelDirectTCPIP
                        ch.setHost(host)
                        ch.setPort(port)
                        ch.connect(config.connectTimeoutMs)
                        ch
                    }
                    val actual = server.start()
                    dynamicServers.add(server)
                    return actual
                }

                override fun stopLocalForward(bindHost: String, bindPort: Int) {
                    runCatching { session.delPortForwardingL(bindHost, bindPort) }
                }

                override fun stopRemoteForward(bindHost: String, bindPort: Int) {
                    runCatching { session.delPortForwardingR(bindHost, bindPort) }
                }

                // ---- SFTP ----
                private val sftpLock = Any()

                private fun <T> withSftp(block: (ChannelSftp) -> T): T =
                    synchronized(sftpLock) {
                        val ch = session.openChannel("sftp") as ChannelSftp
                        ch.connect(config.connectTimeoutMs)
                        try {
                            block(ch)
                        } finally {
                            runCatching { ch.disconnect() }
                        }
                    }

                override fun sftpList(path: String): List<SftpEntry> = withSftp { ch ->
                    val prefix = if (path.endsWith("/")) path else "$path/"
                    @Suppress("UNCHECKED_CAST")
                    val vec = ch.ls(path) as java.util.Vector<ChannelSftp.LsEntry>
                    val out = ArrayList<SftpEntry>()
                    for (e in vec) {
                        val name = e.filename
                        if (name == "." || name == "..") continue
                        val attrs = e.attrs
                        out.add(
                            SftpEntry(
                                name = name,
                                path = prefix + name,
                                isDir = attrs.isDir,
                                size = attrs.size,
                                modifiedAt = attrs.mTime.toLong() * 1000L,
                            )
                        )
                    }
                    out.sortedWith(compareByDescending<SftpEntry> { it.isDir }.thenBy { it.name.lowercase() })
                }

                override fun sftpRead(path: String): ByteArray = withSftp { ch ->
                    ch.get(path).use { it.readBytes() }
                }

                override fun sftpWrite(path: String, data: ByteArray) {
                    withSftp { ch ->
                        java.io.ByteArrayInputStream(data).use { ch.put(it, path, ChannelSftp.OVERWRITE) }
                    }
                }

                override fun sftpDelete(path: String) {
                    withSftp { ch -> ch.rm(path) }
                }

                override fun sftpMkdir(path: String) {
                    withSftp { ch -> ch.mkdir(path) }
                }

                override fun sftpRename(oldPath: String, newPath: String) {
                    withSftp { ch -> ch.rename(oldPath, newPath) }
                }

                override fun close() {
                    for (s in dynamicServers) runCatching { s.close() }
                    dynamicServers.clear()
                    runCatching { channel.disconnect() }
                    reader.interrupt()
                    // Disconnect hops + target in reverse order.
                    for (s in sessions.asReversed()) {
                        runCatching { s.disconnect() }
                    }
                }
            }
        } catch (e: Throwable) {
            for (s in sessions.asReversed()) runCatching { s.disconnect() }
            throw e
        }
    }

    // ---- dedicated SFTP connection (Phase 1) ----

    /**
     * Opens a standalone SFTP session over its OWN SSH connection (does not touch any
     * terminal/shell session). Supports jump chains, proxies and host-key TOFU.
     */
    fun openSftp(config: SshConnectConfig, verifier: HostKeyVerifier): SftpSession {
        SshCrypto.ensureProvider()
        val jsch = JSch()
        val sessions = mutableListOf<Session>()
        var previous: Session? = null
        try {
            for (hop in config.jumpChain) {
                val s = connectLevel(
                    jsch = jsch,
                    host = hop.host,
                    port = hop.port,
                    username = hop.username,
                    auth = hop.auth,
                    proxyConfig = if (previous == null) hop.proxy else null,
                    previous = previous,
                    verifier = verifier,
                    config = config,
                )
                sessions.add(s)
                previous = s
            }
            val session = connectLevel(
                jsch = jsch,
                host = config.host,
                port = config.port,
                username = config.username,
                auth = config.auth,
                proxyConfig = if (previous == null) config.proxy else null,
                previous = previous,
                verifier = verifier,
                config = config,
            )
            sessions.add(session)

            val channel = try {
                session.openChannel("sftp") as ChannelSftp
            } catch (e: Throwable) {
                throw SftpErrors.map(e)
            }
            try {
                channel.connect(config.connectTimeoutMs)
            } catch (e: Throwable) {
                runCatching { channel.disconnect() }
                throw SftpErrors.map(e)
            }
            return JschSftpSession(session, channel, sessions)
        } catch (e: Throwable) {
            for (s in sessions.asReversed()) runCatching { s.disconnect() }
            throw e
        }
    }

    /**
     * Runs a single [command] on a short-lived, dedicated SSH connection (independent of any
     * terminal/shell session) via an `exec` channel, returning stdout (bounded).
     */
    fun exec(
        config: SshConnectConfig,
        verifier: HostKeyVerifier,
        command: String,
        timeoutMs: Int = 8_000,
        maxBytes: Int = 256 * 1024,
    ): String {
        SshCrypto.ensureProvider()
        val jsch = JSch()
        val sessions = mutableListOf<Session>()
        var previous: Session? = null
        try {
            for (hop in config.jumpChain) {
                val s = connectLevel(
                    jsch, hop.host, hop.port, hop.username, hop.auth,
                    if (previous == null) hop.proxy else null, previous, verifier, config,
                )
                sessions.add(s)
                previous = s
            }
            val session = connectLevel(
                jsch, config.host, config.port, config.username, config.auth,
                if (previous == null) config.proxy else null, previous, verifier, config,
            )
            sessions.add(session)

            val channel = session.openChannel("exec") as ChannelExec
            channel.setCommand(command)
            val stdout = channel.inputStream
            channel.connect(timeoutMs)
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            val deadline = System.currentTimeMillis() + timeoutMs
            try {
                while (true) {
                    val avail = stdout.available()
                    if (avail > 0) {
                        val n = stdout.read(buf, 0, minOf(buf.size, avail))
                        if (n > 0 && out.size() < maxBytes) out.write(buf, 0, minOf(n, maxBytes - out.size()))
                        continue
                    }
                    if (channel.isClosed) break
                    if (System.currentTimeMillis() > deadline) break
                    Thread.sleep(20)
                }
            } finally {
                runCatching { channel.disconnect() }
            }
            return out.toString("UTF-8")
        } finally {
            for (s in sessions.asReversed()) runCatching { s.disconnect() }
        }
    }

    /**
     * SSH handshake-level reachability probe (used when a connection goes through a
     * proxy or jump chain, where a plain TCP probe would report a false "offline").
     * Returns elapsed ms, or null when the path/handshake fails.
     */
    fun probeHandshake(config: SshConnectConfig, verifier: HostKeyVerifier, timeoutMs: Int = 6_000): Long? {
        SshCrypto.ensureProvider()
        val jsch = JSch()
        val sessions = mutableListOf<Session>()
        var previous: Session? = null
        val start = System.nanoTime()
        try {
            for (hop in config.jumpChain) {
                val s = connectLevel(
                    jsch, hop.host, hop.port, hop.username, hop.auth,
                    if (previous == null) hop.proxy else null, previous, verifier, config.copy(connectTimeoutMs = timeoutMs),
                )
                sessions.add(s)
                previous = s
            }
            val session = connectLevel(
                jsch, config.host, config.port, config.username, config.auth,
                if (previous == null) config.proxy else null, previous, verifier, config.copy(connectTimeoutMs = timeoutMs),
            )
            sessions.add(session)
            return (System.nanoTime() - start) / 1_000_000L
        } catch (_: Throwable) {
            return null
        } finally {
            for (s in sessions.asReversed()) runCatching { s.disconnect() }
        }
    }

    private fun connectLevel(
        jsch: JSch,
        host: String,
        port: Int,
        username: String,
        auth: SshAuth,
        proxyConfig: SshProxyConfig?,
        previous: Session?,
        verifier: HostKeyVerifier,
        config: SshConnectConfig,
    ): Session {
        val session = jsch.getSession(username, host, port)

        when (auth) {
            is SshAuth.Password -> session.setPassword(auth.password)
            is SshAuth.PrivateKey -> {
                val pass = auth.passphrase?.takeIf { it.isNotEmpty() }?.toByteArray()
                // 6B: 证书认证 — pub 参数传 OpenSSH 证书行时 JSch 走证书身份（UserAuthPublicKey 上送证书 blob）
                val cert = auth.cert?.takeIf { it.isNotBlank() }
                jsch.addIdentity(
                    "yuy-ssh-id-${auth.pem.hashCode()}-${cert?.hashCode() ?: 0}",
                    auth.pem.toByteArray(),
                    cert?.toByteArray(),
                    pass,
                )
            }
            is SshAuth.KeyboardInteractive -> {
                session.userInfo = InteractiveUserInfo(auth.password)
            }
            SshAuth.None -> Unit
        }

        session.setConfig("StrictHostKeyChecking", "no")
        val preferred = if (auth is SshAuth.KeyboardInteractive) {
            "keyboard-interactive"
        } else {
            "publickey,password,keyboard-interactive"
        }
        session.setConfig("PreferredAuthentications", preferred)
        session.setServerAliveInterval(config.keepAliveSeconds * 1000)
        session.setServerAliveCountMax(config.keepAliveCountMax)

        session.hostKeyRepository = hostKeyRepository(host, port, verifier)

        if (previous != null) {
            session.setProxy(ChannelProxy(previous))
        } else if (proxyConfig != null) {
            session.setProxy(buildProxy(proxyConfig))
        }

        session.connect(config.connectTimeoutMs)
        return session
    }

    private fun buildProxy(p: SshProxyConfig): Proxy {
        val proxy: Proxy = when (p.kind) {
            ProxyKind.SOCKS5 -> ProxySOCKS5(p.host, p.port)
            ProxyKind.HTTP -> ProxyHTTP(p.host, p.port)
        }
        if (!p.username.isNullOrEmpty()) {
            when (proxy) {
                is ProxySOCKS5 -> proxy.setUserPasswd(p.username, p.password ?: "")
                is ProxyHTTP -> proxy.setUserPasswd(p.username, p.password ?: "")
            }
        }
        return proxy
    }

    private fun hostKeyRepository(
        host: String,
        port: Int,
        verifier: HostKeyVerifier,
    ): HostKeyRepository = object : HostKeyRepository {
        override fun check(hostKeyHost: String, key: ByteArray): Int {
            val info = HostKeyInfo(
                host = host,
                port = port,
                keyType = HostKeys.parseKeyType(key),
                sha256Fingerprint = HostKeys.fingerprintSha256(key),
                keyBytes = key,
            )
            return if (verifier.verify(info)) HostKeyRepository.OK
            else throw HostKeyRejectedException("Host key rejected")
        }

        override fun add(hostkey: HostKey, ui: UserInfo) = Unit
        override fun remove(host: String, type: String) = Unit
        override fun remove(host: String, type: String, key: ByteArray) = Unit
        override fun getKnownHostsRepositoryID(): String = "yuy-ssh"
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    /** Answers keyboard-interactive prompts with the stored password. */
    private class InteractiveUserInfo(private val password: String?) : UserInfo, UIKeyboardInteractive {
        override fun getPassphrase(): String? = null
        override fun getPassword(): String? = password
        override fun promptPassword(message: String?): Boolean = true
        override fun promptPassphrase(message: String?): Boolean = false
        override fun promptYesNo(message: String?): Boolean = true
        override fun showMessage(message: String?) = Unit

        override fun promptKeyboardInteractive(
            destination: String?,
            name: String?,
            instruction: String?,
            prompt: Array<String>?,
            echo: BooleanArray?,
        ): Array<String> {
            val n = prompt?.size ?: 0
            return Array(n) { password ?: "" }
        }
    }
}
