package com.yuy.ssh.ssh

/** Authentication method for an SSH connection. */
sealed interface SshAuth {
    data class Password(val password: String) : SshAuth
    /**
     * [cert] = OpenSSH 证书行（`ssh-*-cert-v01@openssh.com AAA...`）。非空时 JSch 以证书身份
     * 上送（mwiede/jsch 2.28+ 的 OpenSshCertificateAwareIdentityFile），而不是只送裸公钥。
     */
    data class PrivateKey(
        val pem: String,
        val passphrase: String? = null,
        val cert: String? = null,
    ) : SshAuth
    data class KeyboardInteractive(val password: String?) : SshAuth
    data object None : SshAuth
}

enum class ProxyKind { SOCKS5, HTTP }

data class SshProxyConfig(
    val kind: ProxyKind,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null,
)

/** One hop in a ProxyJump chain (authenticates to this hop before reaching the next/target). */
data class SshJumpHop(
    val host: String,
    val port: Int = 22,
    val username: String,
    val auth: SshAuth,
    val proxy: SshProxyConfig? = null,
)

data class SshConnectConfig(
    val host: String,
    val port: Int = 22,
    val username: String,
    val auth: SshAuth,
    val termType: String = "xterm-256color",
    val cols: Int = 80,
    val rows: Int = 24,
    val keepAliveSeconds: Int = 30,
    val keepAliveCountMax: Int = 3,
    val connectTimeoutMs: Int = 15_000,
    /** 6C: 开启 SSH Agent 转发（把本机已加载的密钥转发给远端 sshd）。 */
    val agentForwarding: Boolean = false,
    /** Direct SOCKS5/HTTP proxy used for the final hop (when there is no jump chain). */
    val proxy: SshProxyConfig? = null,
    /** Ordered ProxyJump hops (first hop is reached directly). */
    val jumpChain: List<SshJumpHop> = emptyList(),
)

/** Synchronous host-key decision callback (may block while a UI prompt is answered). */
fun interface HostKeyVerifier {
    /** Return true to trust the host key, false to reject the connection. */
    fun verify(info: HostKeyInfo): Boolean
}

/** Thrown from the host-key check when the user rejects the key. */
class HostKeyRejectedException(message: String) : RuntimeException(message)

/** A remote file/dir entry from an SFTP listing. */
data class SftpEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val modifiedAt: Long,
    /** UNIX permission bits (e.g. 0644). 0 when unknown. */
    val permissions: Int = 0,
    val isSymlink: Boolean = false,
    val linkTarget: String? = null,
    val ownerId: Int = -1,
    val groupId: Int = -1,
)

/** Handle to an open interactive shell session. */
interface SshSessionHandle {
    val connected: Boolean
    fun write(data: ByteArray)
    fun resize(cols: Int, rows: Int)
    fun close()

    // ---- port forwarding (M5) ----
    /** Returns the actual bound local port. */
    fun startLocalForward(bindHost: String, bindPort: Int, destHost: String, destPort: Int): Int
    /** Returns the actual bound remote port. */
    fun startRemoteForward(bindHost: String, bindPort: Int, destHost: String, destPort: Int): Int
    /** Local SOCKS5 on bindHost:bindPort; returns the actual bound port. */
    fun startDynamicForward(bindHost: String, bindPort: Int): Int
    fun stopLocalForward(bindHost: String, bindPort: Int)
    fun stopRemoteForward(bindHost: String, bindPort: Int)

    // ---- sftp (M6) ----
    fun sftpList(path: String): List<SftpEntry>
    fun sftpRead(path: String): ByteArray
    fun sftpWrite(path: String, data: ByteArray)
    fun sftpDelete(path: String)
    fun sftpMkdir(path: String)
    fun sftpRename(oldPath: String, newPath: String)
}
