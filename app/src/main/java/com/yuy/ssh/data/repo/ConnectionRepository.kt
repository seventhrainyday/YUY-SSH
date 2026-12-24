package com.yuy.ssh.data.repo

import com.yuy.ssh.data.dao.ConnectionDao
import com.yuy.ssh.data.dao.GroupDao
import com.yuy.ssh.data.dao.ProxyDao
import com.yuy.ssh.data.dao.TagDao
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.ConnectionJumpCrossRef
import com.yuy.ssh.data.entity.ConnectionTagCrossRef
import com.yuy.ssh.data.entity.GroupEntity
import com.yuy.ssh.data.entity.ProxyEntity
import com.yuy.ssh.data.entity.TagEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Plain, UI-facing input for creating/updating a connection. [secret] is plaintext. */
data class ConnectionInput(
    val id: Long = 0,
    val name: String = "",
    val host: String = "",
    val port: Int = 22,
    val username: String = "",
    val authType: AuthType = AuthType.PASSWORD,
    val secret: String = "",
    val clearSecret: Boolean = false,
    val proxyId: Long? = null,
    val authIdentityId: Long? = null,
    val jumpIds: List<Long> = emptyList(),
    val postLoginCommand: String = "",
    val vendor: String = "",
    val region: String = "",
    val expireAt: Long? = null,
    val notes: String = "",
    val groupName: String = "",
    val tagNames: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val autoRunSnippets: Boolean = false,
    val agentForwarding: Boolean = false,
    /** 1.13：导入/备份时保留手动顺序；新建默认 0。 */
    val sortOrder: Int = 0,
)

@Singleton
class ConnectionRepository @Inject constructor(
    private val connectionDao: ConnectionDao,
    private val groupDao: GroupDao,
    private val tagDao: TagDao,
    private val proxyDao: ProxyDao,
    private val secretsStore: SecretsStore,
) {
    fun observeConnections(): Flow<List<com.yuy.ssh.data.model.ConnectionWithTags>> =
        connectionDao.observeAll()

    fun observeGroups(): Flow<List<GroupEntity>> = groupDao.observeAll()
    fun observeProxies(): Flow<List<ProxyEntity>> = proxyDao.observeAll()

    suspend fun getConnection(id: Long) = connectionDao.getById(id)

    // ---- 1.13 手动排序（拖拽） ----
    /** 应用新的手动顺序：orders 为 (id, groupId, sortOrder)。 */
    suspend fun applyManualOrder(orders: List<Triple<Long, Long?, Int>>) {
        val now = System.currentTimeMillis()
        for ((id, groupId, order) in orders) connectionDao.setSortOrderAndGroup(id, order, groupId, now)
    }

    /** 只更新分组内顺序（同组拖动，不碰 updatedAt 以免无谓触发同步）。 */
    suspend fun applySortOrders(orders: List<Pair<Long, Int>>) {
        for ((id, order) in orders) connectionDao.setSortOrder(id, order)
    }

    suspend fun applyGroupOrder(orders: List<Pair<Long, Int>>) {
        for ((id, order) in orders) groupDao.setSortOrder(id, order)
    }

    suspend fun allGroups() = groupDao.all()
    suspend fun getJumpIds(id: Long): List<Long> = connectionDao.getJumpIds(id)

    suspend fun saveConnection(input: ConnectionInput): Long {
        val now = System.currentTimeMillis()
        val existing = if (input.id != 0L) connectionDao.getById(input.id)?.connection else null

        val groupId: Long? = input.groupName.trim().takeIf { it.isNotEmpty() }?.let { name ->
            groupDao.findByName(name)?.id ?: groupDao.insert(GroupEntity(name = name))
        }

        var alias = existing?.credentialAlias
        when {
            input.clearSecret -> {
                alias?.let { secretsStore.delete(it) }
                alias = null
            }
            input.secret.isNotEmpty() -> {
                val a = alias ?: secretsStore.newAlias()
                secretsStore.put(a, input.secret)
                alias = a
            }
        }

        val entity = ConnectionEntity(
            id = input.id,
            name = input.name.trim(),
            host = input.host.trim(),
            port = input.port,
            username = input.username.trim(),
            authType = input.authType,
            credentialAlias = alias,
            proxyId = input.proxyId,
            identityId = existing?.identityId,
            authIdentityId = input.authIdentityId,
            postLoginCommand = input.postLoginCommand,
            vendor = input.vendor.trim(),
            region = input.region.trim(),
            expireAt = input.expireAt,
            groupId = groupId,
            isFavorite = input.isFavorite,
            autoRunSnippets = input.autoRunSnippets,
            agentForwarding = input.agentForwarding,
            sortOrder = existing?.sortOrder ?: input.sortOrder,
            lastUsedAt = existing?.lastUsedAt,
            notes = input.notes,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        val id = if (existing == null) {
            connectionDao.insert(entity)
        } else {
            connectionDao.update(entity)
            input.id
        }

        connectionDao.clearTagRefs(id)
        val tagNames = input.tagNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (tagNames.isNotEmpty()) {
            val tagIds = tagNames.map { n -> tagDao.findByName(n)?.id ?: tagDao.insert(TagEntity(name = n)) }
            connectionDao.insertTagRefs(tagIds.map { ConnectionTagCrossRef(id, it) })
        }

        connectionDao.clearJumpRefs(id)
        if (input.jumpIds.isNotEmpty()) {
            connectionDao.insertJumpRefs(
                input.jumpIds.mapIndexed { index, jid -> ConnectionJumpCrossRef(id, jid, index) }
            )
        }
        return id
    }

    /** Duplicates a connection (name + " 副本"), copying secret, tags, jumps, group, identity. */
    suspend fun cloneConnection(id: Long): Long? {
        val cw = connectionDao.getById(id) ?: return null
        val c = cw.connection
        val secret = c.credentialAlias?.let { secretsStore.get(it) } ?: ""
        val groupName = c.groupId?.let { gid ->
            groupDao.observeAll().first().firstOrNull { it.id == gid }?.name
        } ?: ""
        val newId = saveConnection(
            ConnectionInput(
                name = c.name.ifBlank { c.host } + " 副本",
                host = c.host,
                port = c.port,
                username = c.username,
                authType = c.authType,
                secret = secret,
                proxyId = c.proxyId,
                jumpIds = connectionDao.getJumpIds(id),
                postLoginCommand = c.postLoginCommand,
                vendor = c.vendor,
                region = c.region,
                expireAt = c.expireAt,
                notes = c.notes,
                groupName = groupName,
                tagNames = cw.tags.map { it.name },
                isFavorite = false,
                autoRunSnippets = c.autoRunSnippets,
                agentForwarding = c.agentForwarding,
            )
        )
        c.identityId?.let { connectionDao.setIdentity(newId, it, System.currentTimeMillis()) }
        return newId
    }

    suspend fun setConnectionIdentity(id: Long, identityId: Long?) =
        connectionDao.setIdentity(id, identityId, System.currentTimeMillis())

    /** 6C: 只替换跳板链（ssh_config 导入 ProxyJump 时用，不动其它字段）。 */
    suspend fun setJumpChain(id: Long, jumpIds: List<Long>) {
        connectionDao.clearJumpRefs(id)
        if (jumpIds.isNotEmpty()) {
            connectionDao.insertJumpRefs(jumpIds.mapIndexed { index, jid -> ConnectionJumpCrossRef(id, jid, index) })
        }
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) =
        connectionDao.setFavorite(id, favorite, System.currentTimeMillis())

    suspend fun touchLastUsed(id: Long) =
        connectionDao.touchLastUsed(id, System.currentTimeMillis())

    suspend fun deleteConnection(id: Long) {
        connectionDao.getById(id)?.connection?.credentialAlias?.let { secretsStore.delete(it) }
        connectionDao.deleteById(id)
    }

    /** 6B 同步：清空同步范围表（配合全量替换导入）。connections 删除会级联清理标签/跳板关联/端口转发。 */
    suspend fun clearSyncTables() {
        connectionDao.clearAll()
        groupDao.clearAll()
        tagDao.clearAll()
        proxyDao.clearAll()
    }

    suspend fun addProxy(proxy: ProxyEntity): Long = proxyDao.insert(proxy)
    suspend fun getProxy(id: Long): ProxyEntity? = proxyDao.getById(id)
}
