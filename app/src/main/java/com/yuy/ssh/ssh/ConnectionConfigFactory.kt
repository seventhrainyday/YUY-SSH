package com.yuy.ssh.ssh

import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.dao.AuthDao
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.entity.AuthMethod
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
    private val authDao: AuthDao,
) {
    suspend fun build(connection: ConnectionEntity, cols: Int = 80, rows: Int = 24): SshConnectConfig {
        // 6A 认证中心：选了身份 → 用户名与认证方式以身份为准
        val authIdentity = connection.authIdentityId?.let { authDao.getIdentity(it) }
        return SshConnectConfig(
            host = connection.host,
            port = connection.port,
            username = authIdentity?.username?.takeIf { it.isNotBlank() } ?: connection.username,
            auth = authForConnection(connection),
            cols = cols,
            rows = rows,
            proxy = connection.proxyId?.let { loadProxyConfig(it) },
            jumpChain = repo.getJumpIds(connection.id).mapNotNull { loadHop(it) },
            agentForwarding = connection.agentForwarding,
        )
    }

    /** Resolves a connection's auth: an attached identity (private key) wins over its own secret. */
    private suspend fun authForConnection(c: ConnectionEntity): SshAuth {
        c.authIdentityId?.let { aid -> authForIdentity(aid) }?.let { return it }
        val identity = c.identityId?.let { identityDao.getById(it) }
        if (identity != null) {
            val pem = identity.secretAlias?.let { secretsStore.get(it) } ?: ""
            val pass = identity.passphraseAlias?.let { secretsStore.get(it) }
            return SshAuth.PrivateKey(pem, pass)
        }
        val secret = c.credentialAlias?.let { secretsStore.get(it) }
        return authFor(c.authType, secret)
    }

    /** 6A：按认证中心的身份解析出 SshAuth（null = 身份不存在）。 */
    private suspend fun authForIdentity(id: Long): SshAuth? {
        val a = authDao.getIdentity(id) ?: return null
        return when (a.method) {
            AuthMethod.PASSWORD ->
                SshAuth.Password(a.passwordId?.let { authDao.getPassword(it) }?.secretAlias?.let { secretsStore.get(it) } ?: "")
            AuthMethod.KEY -> {
                val k = a.keyId?.let { identityDao.getById(it) }
                SshAuth.PrivateKey(k?.secretAlias?.let { secretsStore.get(it) } ?: "",
                    k?.passphraseAlias?.let { secretsStore.get(it) })
            }
            AuthMethod.CERT -> {
                // 6B: 真证书认证 — 私钥 + 证书行一起交给 JSch（不再只送私钥对应的裸公钥）
                val cert = a.certId?.let { authDao.getCertificate(it) }
                val k = cert?.keyId?.let { identityDao.getById(it) }
                SshAuth.PrivateKey(
                    pem = k?.secretAlias?.let { secretsStore.get(it) } ?: "",
                    passphrase = k?.passphraseAlias?.let { secretsStore.get(it) },
                    cert = cert?.certPublicKey,
                )
            }
        }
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
