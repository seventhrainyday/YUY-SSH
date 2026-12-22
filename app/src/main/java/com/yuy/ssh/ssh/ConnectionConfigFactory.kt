package com.yuy.ssh.ssh

import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.ProxyType
import com.yuy.ssh.data.repo.ConnectionRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Builds an [SshConnectConfig] from a stored connection (credentials/proxy/jumps). */
@Singleton
class ConnectionConfigFactory @Inject constructor(
    private val repo: ConnectionRepository,
    private val secretsStore: SecretsStore,
    private val identityDao: IdentityDao,
) {
    suspend fun build(connection: ConnectionEntity, cols: Int = 80, rows: Int = 24): SshConnectConfig {
        return SshConnectConfig(
            host = connection.host,
            port = connection.port,
            username = connection.username,
            auth = authForConnection(connection),
            cols = cols,
            rows = rows,
            proxy = connection.proxyId?.let { loadProxyConfig(it) },
            jumpChain = repo.getJumpIds(connection.id).mapNotNull { loadHop(it) },
        )
    }

    /** Resolves a connection's auth: an attached identity (private key) wins over its own secret. */
    private suspend fun authForConnection(c: ConnectionEntity): SshAuth {
        val identity = c.identityId?.let { identityDao.getById(it) }
        if (identity != null) {
            val pem = identity.secretAlias?.let { secretsStore.get(it) } ?: ""
            val pass = identity.passphraseAlias?.let { secretsStore.get(it) }
            return SshAuth.PrivateKey(pem, pass)
        }
        val secret = c.credentialAlias?.let { secretsStore.get(it) }
        return authFor(c.authType, secret)
    }

    fun authFor(authType: AuthType, secret: String?): SshAuth = when (authType) {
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
        return SshJumpHop(
            host = c.host,
            port = c.port,
            username = c.username,
            auth = authForConnection(c),
            proxy = c.proxyId?.let { loadProxyConfig(it) },
        )
    }
}
