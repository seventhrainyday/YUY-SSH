package com.pocketssh.backup

import com.pocketssh.data.crypto.SecretsStore
import com.pocketssh.data.dao.KnownHostDao
import com.pocketssh.data.entity.AuthType
import com.pocketssh.data.entity.KnownHostEntity
import com.pocketssh.data.entity.SnippetEntity
import com.pocketssh.data.repo.ConnectionInput
import com.pocketssh.data.repo.ConnectionRepository
import com.pocketssh.data.repo.SnippetRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class ImportSummary(val connections: Int, val snippets: Int, val knownHosts: Int)

/** Encrypted export / import of connections, snippets and known hosts. */
@Singleton
class BackupManager @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val snippetRepo: SnippetRepository,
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
        return BackupData(connections = bc, snippets = snippets, knownHosts = knownHosts)
    }

    private suspend fun applyImport(data: BackupData): ImportSummary {
        val nameToId = HashMap<String, Long>()

        // Pass 1: connections without jump links.
        for (bc in data.connections) {
            val id = connectionRepo.saveConnection(bc.toInput(jumpIds = emptyList(), secret = bc.secret))
            nameToId[bc.name] = id
        }
        // Pass 2: resolve jump chains by connection name.
        for (bc in data.connections) {
            if (bc.jumps.isEmpty()) continue
            val id = nameToId[bc.name] ?: continue
            val jumpIds = bc.jumps.mapNotNull { nameToId[it] }
            if (jumpIds.isNotEmpty()) {
                connectionRepo.saveConnection(
                    bc.toInput(jumpIds = jumpIds, secret = "").copy(id = id)
                )
            }
        }

        var snipCount = 0
        for (s in data.snippets) {
            snippetRepo.save(SnippetEntity(category = s.category, title = s.title, command = s.command))
            snipCount++
        }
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
        return ImportSummary(data.connections.size, snipCount, khCount)
    }

    private fun BackupConnection.toInput(jumpIds: List<Long>, secret: String): ConnectionInput = ConnectionInput(
        name = name,
        host = host,
        port = port,
        username = username,
        authType = runCatching { AuthType.valueOf(authType) }.getOrDefault(AuthType.PASSWORD),
        secret = secret,
        proxyId = null,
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
