package com.yuy.ssh.backup

import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.dao.AuthDao
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.dao.KnownHostDao
import com.yuy.ssh.data.db.AppDatabase
import com.yuy.ssh.data.entity.AuthIdentityEntity
import com.yuy.ssh.data.entity.AuthMethod
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.entity.CertificateEntity
import com.yuy.ssh.data.entity.PasswordEntryEntity
import com.yuy.ssh.data.entity.ForwardType
import com.yuy.ssh.data.entity.IdentityEntity
import com.yuy.ssh.data.entity.KnownHostEntity
import com.yuy.ssh.data.entity.PortForwardEntity
import com.yuy.ssh.data.entity.ProxyEntity
import com.yuy.ssh.data.entity.ProxyType
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.data.repo.ConnectionInput
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.data.repo.SnippetRepository
import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class ImportSummary(
    val connections: Int,
    val snippets: Int,
    val knownHosts: Int,
    val proxies: Int = 0,
    val portForwards: Int = 0,
    val identities: Int = 0,
    /** Non-fatal problems (missing identity, skipped/renamed key, ...). Shown to the user. */
    val warnings: List<String> = emptyList(),
)

/** What to do when an imported identity has the same name as an existing one (default: SKIP). */
enum class IdentityConflict { SKIP, RENAME, OVERWRITE }

/** Encrypted export / import of connections, snippets, known hosts, proxies and port forwards. */
@Singleton
class BackupManager @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val snippetRepo: SnippetRepository,
    private val portForwardRepository: PortForwardRepository,
    private val knownHostDao: KnownHostDao,
    private val identityDao: IdentityDao,
    private val authDao: AuthDao,
    private val db: AppDatabase,
    private val secretsStore: SecretsStore,
    private val appSettings: AppSettings,
) {
    /** 6B WebDAV 同步用：明文快照数据（调用方负责加密后再上传）。 */
    suspend fun snapshotData(): BackupData = buildBackupData()

    /**
     * 6B：用合并后的快照替换本地同步范围的全部数据（单事务）。
     * 顺序：记下旧密文别名 → 清空同步范围表 → 按快照全量导入 → 删掉不再被引用的旧密文。
     * 同步配置自己的 WebDAV 密码/同步密码虽也在 secrets 表，但不属于被清空的表，
     * 不在 oldAliases 里，不会被误删。
     */
    suspend fun applySyncSnapshot(data: BackupData): ImportSummary = db.withTransaction {
        val oldAliases = collectSyncAliases()
        clearSyncTables()
        val summary = applyImport(data, IdentityConflict.OVERWRITE)
        val kept = collectSyncAliases()
        for (a in oldAliases) if (a !in kept) runCatching { secretsStore.delete(a) }
        summary
    }

    private suspend fun collectSyncAliases(): Set<String> {
        val out = HashSet<String>()
        connectionRepo.observeConnections().first().forEach { it.connection.credentialAlias?.let(out::add) }
        connectionRepo.observeProxies().first().forEach { it.passwordAlias?.let(out::add) }
        identityDao.getAll().forEach { e -> e.secretAlias?.let(out::add); e.passphraseAlias?.let(out::add) }
        authDao.getPasswords().forEach { it.secretAlias?.let(out::add) }
        return out
    }

    private suspend fun clearSyncTables() {
        portForwardRepository.clearAll()
        connectionRepo.clearSyncTables()
        snippetRepo.clearAll()
        knownHostDao.clearAll()
        identityDao.clearAll()
        authDao.clearIdentities()
        authDao.clearCertificates()
        authDao.clearPasswords()
    }

    suspend fun exportEncrypted(passphrase: String): String {
        val data = buildBackupData()
        val json = BackupCodec.encode(data)
        return PassphraseCrypto.encrypt(passphrase, json.toByteArray(Charsets.UTF_8))
    }

    suspend fun importEncrypted(
        passphrase: String,
        payload: String,
        identityConflict: IdentityConflict = IdentityConflict.SKIP,
    ): ImportSummary {
        val json = String(PassphraseCrypto.decrypt(passphrase, payload.trim()), Charsets.UTF_8)
        val data = BackupCodec.decode(json)
        // All-or-nothing: any failure rolls back the whole import.
        return db.withTransaction { applyImport(data, identityConflict) }
    }

    private suspend fun buildBackupData(): BackupData {
        val conns = connectionRepo.observeConnections().first()
        val idToName = conns.associate { it.connection.id to it.connection.name }
        val groups = connectionRepo.observeGroups().first().associateBy { it.id }
        val proxies = connectionRepo.observeProxies().first().associateBy { it.id }
        val identities = identityDao.observeAll().first()
        val idToIdentityName = identities.associate { it.id to it.name }
        val authIdentities = authDao.getIdentities()
        val authIdToName = authIdentities.associate { it.id to it.name }
        val certs = authDao.observeCertificates().first()
        val certIdToName = certs.associate { it.id to it.name }
        val passwords = authDao.observePasswords().first()
        val passwordIdToName = passwords.associate { it.id to it.name }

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
                sortOrder = c.sortOrder,
                tags = cw.tags.map { it.name },
                isFavorite = c.isFavorite,
                jumps = connectionRepo.getJumpIds(c.id).mapNotNull { idToName[it] },
                proxyName = proxies[c.proxyId]?.name ?: "",
                identityName = c.identityId?.let { idToIdentityName[it] } ?: "",
                autoRunSnippets = c.autoRunSnippets,
                authIdentityName = c.authIdentityId?.let { authIdToName[it] } ?: "",
                agentForwarding = c.agentForwarding,
            )
        }
        val backupGroups = groups.values.sortedWith(compareBy({ it.sortOrder }, { it.name })).map {
            BackupGroup(name = it.name, sortOrder = it.sortOrder)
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

        val backupIdentities = identities.map { i ->
            BackupIdentity(
                name = i.name,
                keyType = i.keyType,
                publicKey = i.publicKey,
                fingerprint = i.fingerprint,
                privateKey = i.secretAlias?.let { secretsStore.get(it) } ?: "",
                passphrase = i.passphraseAlias?.let { secretsStore.get(it) } ?: "",
            )
        }

        val backupAuthIdentities = authIdentities.map { a ->
            BackupAuthIdentity(
                name = a.name, username = a.username, method = a.method.name,
                keyName = a.keyId?.let { idToIdentityName[it] } ?: "",
                certName = a.certId?.let { certIdToName[it] } ?: "",
                passwordName = a.passwordId?.let { passwordIdToName[it] } ?: "",
            )
        }
        val backupCerts = certs.map { c ->
            BackupCert(
                name = c.name, certPublicKey = c.certPublicKey,
                keyName = c.keyId?.let { idToIdentityName[it] } ?: "",
                keyType = c.keyType, principals = c.principals,
                validAfter = c.validAfter, validBefore = c.validBefore, fingerprint = c.fingerprint,
            )
        }
        val backupPasswords = passwords.map { p ->
            BackupPassword(name = p.name, username = p.username,
                password = p.secretAlias?.let { secretsStore.get(it) } ?: "")
        }

        return BackupData(
            groups = backupGroups,
            connections = bc,
            snippets = snippets,
            knownHosts = knownHosts,
            proxies = backupProxies,
            portForwards = backupForwards,
            identities = backupIdentities,
            authIdentities = backupAuthIdentities,
            certificates = backupCerts,
            passwords = backupPasswords,
            settings = BackupSettings(
                themeMode = appSettings.themeMode.value.name,
                appThemeId = appSettings.appThemeId.value,
                terminalThemeId = appSettings.terminalThemeId.value,
                terminalFontSp = appSettings.terminalFontSp.value,
                keepScreenOn = appSettings.keepScreenOn.value,
                keyboardTwoRows = appSettings.keyboardTwoRows.value,
                haptics = appSettings.haptics.value,
                keyboardKeyOrder = appSettings.keyboardKeyOrder.value,
                glassEnabled = appSettings.glassEnabled.value,
                glassDim = appSettings.glassDim.value,
                terminalFollowApp = appSettings.terminalFollowApp.value,
                dynamicColor = appSettings.dynamicColor.value,
            ),
        )
    }

    private suspend fun applyImport(data: BackupData, conflict: IdentityConflict): ImportSummary {
        val warnings = mutableListOf<String>()

        // 0) identities (connections reference them by name)
        val identityNameToId = HashMap<String, Long>()
        val existingByName = identityDao.getAll().associateBy { it.name }
        for (bi in data.identities) {
            val existing = existingByName[bi.name]
            when {
                existing == null -> identityNameToId[bi.name] = insertIdentity(bi, bi.name)
                conflict == IdentityConflict.SKIP -> {
                    identityNameToId[bi.name] = existing.id
                    warnings += "密钥「${bi.name}」已存在：已跳过（沿用现有密钥）"
                }
                conflict == IdentityConflict.OVERWRITE -> {
                    overwriteIdentity(existing, bi)
                    identityNameToId[bi.name] = existing.id
                }
                conflict == IdentityConflict.RENAME -> {
                    val newName = uniqueIdentityName(bi.name, existingByName.keys)
                    identityNameToId[bi.name] = insertIdentity(bi, newName)
                    warnings += "密钥「${bi.name}」已存在：已另存为「$newName」"
                }
            }
        }

        // 0b) 6A 认证中心：密码条目 → 证书 → 身份（都按 name 解析引用）
        val passwordNameToId = HashMap<String, Long>()
        for (bp in data.passwords) {
            val alias = if (bp.password.isNotEmpty()) {
                secretsStore.newAlias().also { secretsStore.put(it, bp.password) }
            } else null
            val now = System.currentTimeMillis()
            passwordNameToId[bp.name] = authDao.insertPassword(
                PasswordEntryEntity(name = bp.name, username = bp.username, secretAlias = alias,
                    note = "", createdAt = now, updatedAt = now)
            )
        }
        val certNameToId = HashMap<String, Long>()
        for (bc2 in data.certificates) {
            val now = System.currentTimeMillis()
            certNameToId[bc2.name] = authDao.insertCertificate(
                CertificateEntity(
                    name = bc2.name, certPublicKey = bc2.certPublicKey,
                    keyId = bc2.keyName.takeIf { it.isNotEmpty() }?.let { identityNameToId[it] },
                    keyType = bc2.keyType, principals = bc2.principals,
                    validAfter = bc2.validAfter, validBefore = bc2.validBefore,
                    fingerprint = bc2.fingerprint, createdAt = now, updatedAt = now,
                )
            )
        }
        val authIdentityNameToId = HashMap<String, Long>()
        for (ba in data.authIdentities) {
            val now = System.currentTimeMillis()
            val method = runCatching { AuthMethod.valueOf(ba.method) }.getOrDefault(AuthMethod.KEY)
            authIdentityNameToId[ba.name] = authDao.insertIdentity(
                AuthIdentityEntity(
                    name = ba.name, username = ba.username, method = method,
                    keyId = ba.keyName.takeIf { it.isNotEmpty() }?.let { identityNameToId[it] },
                    certId = ba.certName.takeIf { it.isNotEmpty() }?.let { certNameToId[it] },
                    passwordId = ba.passwordName.takeIf { it.isNotEmpty() }?.let { passwordNameToId[it] },
                    createdAt = now, updatedAt = now,
                )
            )
        }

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

            val authId = bc.authIdentityName.takeIf { it.isNotEmpty() }?.let { authIdentityNameToId[it] }
            if (authId != null) {
                authDao.setConnectionIdentity(id, authId, System.currentTimeMillis())
            } else if (bc.authIdentityName.isNotEmpty()) {
                warnings += "连接「${bc.name}」引用的身份「${bc.authIdentityName}」不在备份中：未绑定身份"
            }

            val identityId = bc.identityName.takeIf { it.isNotEmpty() }?.let { identityNameToId[it] }
            if (identityId != null) {
                connectionRepo.setConnectionIdentity(id, identityId)
            } else if (bc.identityName.isNotEmpty()) {
                warnings += "连接「${bc.name}」引用的密钥「${bc.identityName}」不在备份中：未绑定，可能需要重新选择密钥"
            } else if (bc.authType == "PRIVATE_KEY" && bc.secret.isEmpty()) {
                warnings += "连接「${bc.name}」认证方式为私钥但没有可用私钥（备份未包含）：导入后无法认证"
            }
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
                val authId2 = bc.authIdentityName.takeIf { it.isNotEmpty() }?.let { authIdentityNameToId[it] }
                if (authId2 != null) authDao.setConnectionIdentity(id, authId2, System.currentTimeMillis())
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

        // 1.13：分组顺序（连接导入时按名字建好分组，这里回填 sortOrder）
        for (bg in data.groups) {
            if (bg.name.isBlank()) continue
            val g = db.groupDao().findByName(bg.name) ?: continue
            db.groupDao().setSortOrder(g.id, bg.sortOrder)
        }

        data.settings?.let { st -> applySettings(st) }

        return ImportSummary(
            connections = data.connections.size,
            snippets = snipCount,
            knownHosts = khCount,
            proxies = proxyNameToId.size,
            portForwards = fwdCount,
            identities = identityNameToId.size,
            warnings = warnings,
        )
    }

    private fun applySettings(st: BackupSettings) {
        if (st.appThemeId.isNotBlank()) appSettings.setAppThemeId(st.appThemeId)
        if (st.themeMode.isNotBlank()) com.yuy.ssh.ui.theme.ThemeMode.fromName(st.themeMode).let { appSettings.setThemeMode(it) }
        if (st.terminalFontSp > 0f) appSettings.setTerminalFontSp(st.terminalFontSp.coerceIn(8f, 24f))
        st.keepScreenOn?.let { appSettings.setKeepScreenOn(it) }
        st.keyboardTwoRows?.let { appSettings.setKeyboardTwoRows(it) }
        st.haptics?.let { appSettings.setHaptics(it) }
        if (st.keyboardKeyOrder.isNotEmpty()) appSettings.setKeyboardKeyOrder(st.keyboardKeyOrder)
        st.glassEnabled?.let { appSettings.setGlassEnabled(it) }
        st.glassDim?.let { appSettings.setGlassDim(it) }
        st.terminalFollowApp?.let { appSettings.setTerminalFollowApp(it) }
        st.dynamicColor?.let { appSettings.setDynamicColor(it) }
        if (st.terminalThemeId.isNotBlank()) appSettings.setTerminalThemeId(st.terminalThemeId)
    }

    private suspend fun insertIdentity(bi: BackupIdentity, name: String): Long {
        val privateAlias = bi.privateKey.takeIf { it.isNotEmpty() }
            ?.let { secretsStore.newAlias().also { a -> secretsStore.put(a, it) } }
        val passAlias = bi.passphrase.takeIf { it.isNotEmpty() }
            ?.let { secretsStore.newAlias().also { a -> secretsStore.put(a, it) } }
        val now = System.currentTimeMillis()
        return identityDao.insert(
            IdentityEntity(
                name = name,
                keyType = bi.keyType,
                publicKey = bi.publicKey,
                fingerprint = bi.fingerprint,
                secretAlias = privateAlias,
                passphraseAlias = passAlias,
                comment = "",
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    private suspend fun overwriteIdentity(existing: IdentityEntity, bi: BackupIdentity) {
        val privateAlias = bi.privateKey.takeIf { it.isNotEmpty() }
            ?.let { secretsStore.newAlias().also { a -> secretsStore.put(a, it) } }
            ?: existing.secretAlias
        val passAlias = bi.passphrase.takeIf { it.isNotEmpty() }
            ?.let { secretsStore.newAlias().also { a -> secretsStore.put(a, it) } }
        identityDao.update(
            existing.copy(
                keyType = bi.keyType,
                publicKey = bi.publicKey,
                fingerprint = bi.fingerprint,
                secretAlias = privateAlias,
                passphraseAlias = passAlias,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    private fun uniqueIdentityName(base: String, taken: Collection<String>): String {
        var i = 1
        while (true) {
            val candidate = if (i == 1) "$base (导入)" else "$base (导入 $i)"
            if (candidate !in taken) return candidate
            i++
        }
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
            autoRunSnippets = autoRunSnippets,
            agentForwarding = agentForwarding,
            sortOrder = sortOrder,
        )
}
