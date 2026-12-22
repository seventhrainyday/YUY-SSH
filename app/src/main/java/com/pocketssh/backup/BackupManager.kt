package com.pocketssh.backup

import com.pocketssh.data.crypto.SecretsStore
import com.pocketssh.data.dao.KnownHostDao
import com.pocketssh.data.entity.AuthType
import com.pocketssh.data.entity.ForwardType
import com.pocketssh.data.entity.KnownHostEntity
import com.pocketssh.data.entity.PortForwardEntity
import com.pocketssh.data.entity.ProxyEntity
import com.pocketssh.data.entity.ProxyType
import com.pocketssh.data.entity.SnippetEntity
import com.pocketssh.data.repo.ConnectionInput
import com.pocketssh.data.repo.ConnectionRepository
import com.pocketssh.data.repo.PortForwardRepository
import com.pocketssh.data.repo.SnippetRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class ImportSummary(
    val connections: Int,
    val snippets: Int,
    val knownHosts: Int,
    val proxies: Int = 0,
    val portForwards: Int = 0,
)

/** Encrypted export / import of connections, snippets, known hosts, proxies and port forwards. */
@Singleton
class BackupManager @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val snippetRepo: SnippetRepository,
    private val portForwardRepository: PortForwardRepository,
    private val knownHostDao: KnownHostDao,
    private val secretsStore: SecretsStore,
) {
    suspend fun exportEncrypted(passphrase: String): String {
        val data = buildBackupData()
        val json = BackupCodec.encode(data)
        return PassphraseCrypto.encrypt(passphrase, json.toByteArray(Charsets.UTF_8))
    }

    suspend fun importEncrypted(passphrase: String, payload: String): ImportSummary {
        val json = String(PassphraseCrypto.decrypt(passphrase, payload.trim()), Charsets.UTF_8)
        return applyImport(BackupCodec.decode(json))
    }

    private suspend fun buildBackupData(): BackupData {
        val conns = connectionRepo.observeConnections().first()
        val idToName = conns.associate { it.connection.id to it.connection.name }
        val groups = connectionRepo.observeGroups().first().associateBy { it.id }
        val proxies = connectionRepo.observeProxies().first().associateBy { it.id }

        val bc = conns.map { cw ->
            val c = cw.connection
            BackupConnection(
                name = c.name,
                host = c.host,
                port = c.port,
                username = c.username,
                authType = c.authType.name,
                secret = c.credentialAlias?.let { secretsStore.get(it) } ?: "",
                postLoginCommand = c.postLoginCommand,
                vendor = c.vendor,
                region = c.region,
                expireAt = c.expireAt ?: -1L,
                notes = c.notes,
                group = groups[c.groupId]?.name ?: "",
                tags = cw.tags.map { it.name },
                isFavorite = c.isFavorite,
                jumps = connectionRepo.getJumpIds(c.id).mapNotNull { idToName[it] },
                proxyName = proxies[c.proxyId]?.name ?: "",
            )
        }
        val snippets = snippetRepo.observeAll().first().map { BackupSnippet(it.category, it.title, it.command) }
        val knownHosts = knownHostDao.observeAll().first().map {
            BackupKnownHost(it.host, it.port, it.keyType, it.sha256Fingerprint)
        }
        val backupProxies = connectionRepo.observeProxies().first().map { p ->
            BackupProxy(
                name = p.name,
                type = p.type.name,
                host = p.host,
                port = p.port,
                username = p.username,
                password = p.passwordAlias?.let { secretsStore.get(it) } ?: "",
            )
        }
        val backupForwards = portForwardRepository.getAll().mapNotNull { f ->
            val cname = idToName[f.connectionId] ?: return@mapNotNull null
            BackupPortForward(
                connectionName = cname,
                type = f.type.name,
                bindHost = f.bindHost,
                bindPort = f.bindPort,
                destHost = f.destHost,
                destPort = f.destPort,
                autoStart = f.autoStart,
            )
        }

        return BackupData(
            connections = bc,
            snippets = snippets,
            knownHosts = knownHosts,
            proxies = backupProxies,
            portForwards = backupForwards,
        )
    }

    private suspend fun applyImport(data: BackupData): ImportSummary {
        // 1) proxies first (connections reference them by name)
        val proxyNameToId = HashMap<String, Long>()
        for (p in data.proxies) {
            val alias = if (p.password.isNotEmpty()) {
                secretsStore.newAlias().also { secretsStore.put(it, p.password) }
            } else null
            val id = connectionRepo.addProxy(
                ProxyEntity(
                    name = p.name,
                    type = runCatching { ProxyType.valueOf(p.type) }.getOrDefault(ProxyType.SOCKS5),
                    host = p.host,
                    port = p.port,
                    username = p.username,
                    passwordAlias = alias,
                )
            )
            proxyNameToId[p.name] = id
        }

        // 2) connections (pass 1: no jumps)
        val nameToId = HashMap<String, Long>()
        for (bc in data.connections) {
            val proxyId = bc.proxyName.takeIf { it.isNotEmpty() }?.let { proxyNameToId[it] }
            val id = connectionRepo.saveConnection(
                bc.toInput(jumpIds = emptyList(), secret = bc.secret, proxyId = proxyId)
            )
            nameToId[bc.name] = id
        }
        // 3) connections (pass 2: resolve jump chain by name)
        for (bc in data.connections) {
            if (bc.jumps.isEmpty()) continue
            val id = nameToId[bc.name] ?: continue
            val jumpIds = bc.jumps.mapNotNull { nameToId[it] }
            if (jumpIds.isNotEmpty()) {
                val proxyId = bc.proxyName.takeIf { it.isNotEmpty() }?.let { proxyNameToId[it] }
                connectionRepo.saveConnection(
                    bc.toInput(jumpIds = jumpIds, secret = "", proxyId = proxyId).copy(id = id)
                )
            }
        }

        // 4) snippets
        var snipCount = 0
        for (s in data.snippets) {
            snippetRepo.save(SnippetEntity(category = s.category, title = s.title, command = s.command))
            snipCount++
        }
        // 5) known hosts
        var khCount = 0
        for (k in data.knownHosts) {
            knownHostDao.upsert(
                KnownHostEntity(
                    host = k.host,
                    port = k.port,
                    keyType = k.keyType,
                    sha256Fingerprint = k.fingerprint,
                    addedAt = System.currentTimeMillis(),
                )
            )
            khCount++
        }
        // 6) port forwards (bound to connection by name)
        var fwdCount = 0
        for (f in data.portForwards) {
            val cid = nameToId[f.connectionName] ?: continue
            portForwardRepository.save(
                PortForwardEntity(
                    connectionId = cid,
                    type = runCatching { ForwardType.valueOf(f.type) }.getOrDefault(ForwardType.LOCAL),
                    bindHost = f.bindHost,
                    bindPort = f.bindPort,
                    destHost = f.destHost,
                    destPort = f.destPort,
                    autoStart = f.autoStart,
                )
            )
            fwdCount++
        }

        return ImportSummary(
            connections = data.connections.size,
            snippets = snipCount,
            knownHosts = khCount,
            proxies = proxyNameToId.size,
            portForwards = fwdCount,
        )
    }

    private fun BackupConnection.toInput(jumpIds: List<Long>, secret: String, proxyId: Long?): ConnectionInput =
        ConnectionInput(
            name = name,
            host = host,
            port = port,
            username = username,
            authType = runCatching { AuthType.valueOf(authType) }.getOrDefault(AuthType.PASSWORD),
            secret = secret,
            proxyId = proxyId,
            jumpIds = jumpIds,
            postLoginCommand = postLoginCommand,
            vendor = vendor,
            region = region,
            expireAt = expireAt.takeIf { it >= 0 },
            notes = notes,
            groupName = group,
            tagNames = tags,
            isFavorite = isFavorite,
        )
}
