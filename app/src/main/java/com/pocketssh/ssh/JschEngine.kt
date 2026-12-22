package com.pocketssh.ssh

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo

/**
 * Pure-JVM SSH engine built on mwiede/jsch (BSD-style). No Android imports, so it
 * is unit-testable on the JVM and reusable from a foreground service.
 *
 * Opens a PTY shell channel with xterm-256color, streams server output to [onOutput],
 * and accepts input via [SshSessionHandle.write].
 */
class JschEngine {

    fun open(
        config: SshConnectConfig,
        verifier: HostKeyVerifier,
        onOutput: (ByteArray) -> Unit,
        onDisconnected: (Throwable?) -> Unit,
    ): SshSessionHandle {
        val jsch = JSch()
        val session = jsch.getSession(config.username, config.host, config.port)

        when (val auth = config.auth) {
            is SshAuth.Password -> session.setPassword(auth.password)
            is SshAuth.PrivateKey -> session.setPassword(auth.passphrase ?: "")
            SshAuth.None -> Unit
        }
        session.setConfig("StrictHostKeyChecking", "no")
        session.setConfig("PreferredAuthentications", "password,keyboard-interactive,publickey")
        session.setServerAliveInterval(config.keepAliveSeconds * 1000)
        session.setServerAliveCountMax(config.keepAliveCountMax)

        session.hostKeyRepository = object : HostKeyRepository {
            override fun check(host: String, key: ByteArray): Int {
                val info = HostKeyInfo(
                    host = config.host,
                    port = config.port,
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
            override fun getKnownHostsRepositoryID(): String = "pocketssh"
            override fun getHostKey(): Array<HostKey> = emptyArray()
            override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
        }

        session.connect(config.connectTimeoutMs)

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

        return object : SshSessionHandle {
            override val connected: Boolean
                get() = session.isConnected && channel.isConnected

            override fun write(data: ByteArray) {
                try {
                    outputStream.write(data)
                    outputStream.flush()
                } catch (_: Exception) {
                }
            }

            override fun resize(cols: Int, rows: Int) {
                try {
                    channel.setPtySize(cols, rows, 0, 0)
                } catch (_: Exception) {
                }
            }

            override fun close() {
                try {
                    channel.disconnect()
                } catch (_: Exception) {
                }
                try {
                    session.disconnect()
                } catch (_: Exception) {
                }
                reader.interrupt()
            }
        }
    }
}
