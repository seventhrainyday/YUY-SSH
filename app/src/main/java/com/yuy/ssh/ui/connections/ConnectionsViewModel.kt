package com.yuy.ssh.ui.connections

import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.data.repo.SnippetRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.GroupEntity
import com.yuy.ssh.data.model.ConnectionWithTags
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.ssh.ConnectionConfigFactory
import com.yuy.ssh.ssh.HostKeyVerifier
import com.yuy.ssh.ssh.HostProbe
import com.yuy.ssh.ssh.JschEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HostSort { RECENT, NAME, EXPIRY }

/** How a host was probed: a direct TCP connect, or an SSH handshake through a jump/proxy path. */
enum class ProbeKind { DIRECT, JUMP, PROXY }

fun probeKindLabel(kind: ProbeKind): String = when (kind) {
    ProbeKind.DIRECT -> "直连"
    ProbeKind.JUMP -> "经跳板"
    ProbeKind.PROXY -> "经代理"
}

data class HostStatus(
    val online: Boolean? = null,
    val latencyMs: Long? = null,
    val checkedAt: Long = 0,
    val kind: ProbeKind = ProbeKind.DIRECT,
)

data class ConnectionsUiState(
    val connections: List<ConnectionWithTags> = emptyList(),
    val groups: List<GroupEntity> = emptyList(),
    val query: String = "",
    val groupFilterId: Long? = null,
    val favoritesOnly: Boolean = false,
    val sort: HostSort = HostSort.RECENT,
    val collapsedGroups: Set<Long> = emptySet(),
    val selection: Set<Long> = emptySet(),
    val statuses: Map<Long, HostStatus> = emptyMap(),
    val probing: Boolean = false,
    val totalCount: Int = 0,
    val loading: Boolean = true,
    /** 6A：connectionId → 证书到期提醒文案（身份绑定了证书且已过期/7 天内到期） */
    val certWarn: Map<Long, String> = emptyMap(),
)

private data class HostsControls(
    val query: String = "",
    val groupFilterId: Long? = null,
    val favoritesOnly: Boolean = false,
    val sort: HostSort = HostSort.RECENT,
    val collapsedGroups: Set<Long> = emptySet(),
    val selection: Set<Long> = emptySet(),
)

@HiltViewModel
class ConnectionsViewModel @Inject constructor(
    private val repo: ConnectionRepository,
    private val configFactory: ConnectionConfigFactory,
    snippetRepo: SnippetRepository,
    authDao: com.yuy.ssh.data.dao.AuthDao,
    syncManager: com.yuy.ssh.sync.SyncManager,
) : ViewModel() {

    /** 6B：同步状态（主机页顶部状态条 + 点击进同步页）。 */
    val syncStatus: StateFlow<com.yuy.ssh.sync.SyncStatus> = syncManager.status

    /** 5D palette: snippets are searchable by title from the hosts page. */
    val snippets: StateFlow<List<SnippetEntity>> = snippetRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val controls = MutableStateFlow(HostsControls())
    private val statuses = MutableStateFlow<Map<Long, HostStatus>>(emptyMap())
    private val _probing = MutableStateFlow(false)
    val probing: StateFlow<Boolean> = _probing.asStateFlow()
    private var probeJob: Job? = null

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** identityId → 证书到期提醒（过期 / 7 天内到期），null = 不提醒 */
    private val certWarnByIdentity = combine(
        authDao.observeIdentities(),
        authDao.observeCertificates(),
    ) { ids, certs ->
        val nowSec = System.currentTimeMillis() / 1000
        val certById = certs.associateBy { it.id }
        ids.associate { idt ->
            val c = idt.certId?.let { certById[it] }
            idt.id to when {
                c == null -> null
                c.validBefore in 1 until nowSec -> "证书已过期"
                c.validBefore >= nowSec && c.validBefore - nowSec <= 7 * 86400 ->
                    "证书 ${(c.validBefore - nowSec) / 86400} 天后到期"
                else -> null
            }
        }
    }

    private val groupsWithWarn = combine(
        repo.observeGroups(),
        certWarnByIdentity,
    ) { g, w -> g to w }

    val uiState: StateFlow<ConnectionsUiState> = combine(
        repo.observeConnections(),
        groupsWithWarn,
        controls,
        statuses,
        _probing,
    ) { conns, gw, ctl, st, probing ->
        val groups = gw.first
        val certWarn = gw.second
        val filtered = conns.filter { cw ->
            val c = cw.connection
            val matchesQuery = ctl.query.isBlank() ||
                listOf(c.name, c.host, c.username, c.vendor, c.region, c.notes)
                    .any { it.contains(ctl.query, ignoreCase = true) } ||
                cw.tags.any { it.name.contains(ctl.query, ignoreCase = true) }
            val matchesGroup = ctl.groupFilterId == null || c.groupId == ctl.groupFilterId
            val matchesFavorite = !ctl.favoritesOnly || c.isFavorite
            matchesQuery && matchesGroup && matchesFavorite
        }.sortedWith(
            compareByDescending<ConnectionWithTags> { it.connection.isFavorite }.then(sortFor(ctl.sort))
        )
        ConnectionsUiState(
            connections = filtered,
            groups = groups,
            query = ctl.query,
            groupFilterId = ctl.groupFilterId,
            favoritesOnly = ctl.favoritesOnly,
            sort = ctl.sort,
            collapsedGroups = ctl.collapsedGroups,
            selection = ctl.selection,
            statuses = st,
            probing = probing,
            totalCount = conns.size,
            loading = false,
            certWarn = filtered.mapNotNull { cw ->
                val aid = cw.connection.authIdentityId ?: return@mapNotNull null
                val txt = certWarn[aid] ?: return@mapNotNull null
                cw.connection.id to txt
            }.toMap(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectionsUiState(loading = true))

    private fun sortFor(sort: HostSort): Comparator<ConnectionWithTags> = when (sort) {
        HostSort.RECENT -> compareByDescending<ConnectionWithTags> { it.connection.lastUsedAt ?: 0L }
            .thenBy { it.connection.name.lowercase() }
        HostSort.NAME -> compareBy { it.connection.name.lowercase() }
        HostSort.EXPIRY -> compareBy<ConnectionWithTags> { it.connection.expireAt ?: Long.MAX_VALUE }
            .thenBy { it.connection.name.lowercase() }
    }

    fun onQueryChange(value: String) = controls.update { it.copy(query = value) }
    fun onGroupFilter(id: Long?) = controls.update { it.copy(groupFilterId = id) }
    fun onToggleFavoritesOnly() = controls.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    fun setSort(sort: HostSort) = controls.update { it.copy(sort = sort) }

    fun toggleGroupCollapsed(groupId: Long) = controls.update {
        it.copy(collapsedGroups = if (groupId in it.collapsedGroups) it.collapsedGroups - groupId else it.collapsedGroups + groupId)
    }

    fun enterSelection(id: Long) = controls.update { it.copy(selection = it.selection + id) }
    fun toggleSelection(id: Long) = controls.update {
        it.copy(selection = if (id in it.selection) it.selection - id else it.selection + id)
    }
    fun clearSelection() = controls.update { it.copy(selection = emptySet()) }
    fun selectAllVisible() = controls.update { it.copy(selection = uiState.value.connections.map { c -> c.connection.id }.toSet()) }

    fun toggleFavorite(cw: ConnectionWithTags) = viewModelScope.launch {
        repo.setFavorite(cw.connection.id, !cw.connection.isFavorite)
    }

    fun onConnectionOpened(id: Long) = viewModelScope.launch {
        repo.touchLastUsed(id)
    }

    fun clone(id: Long) = viewModelScope.launch {
        repo.cloneConnection(id)
        _message.value = "已克隆主机"
    }

    fun delete(id: Long) = viewModelScope.launch {
        repo.deleteConnection(id)
        controls.update { it.copy(selection = it.selection - id) }
    }

    fun deleteSelected() {
        val ids = uiState.value.selection
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { repo.deleteConnection(it) }
            controls.update { it.copy(selection = emptySet()) }
            _message.value = "已删除 ${ids.size} 台主机"
        }
    }

    // ---- online / latency probe (path-aware) ----

    fun probe(id: Long) {
        val c = uiState.value.connections.firstOrNull { it.connection.id == id }?.connection ?: return
        viewModelScope.launch { probeOne(c) }
    }

    fun probeSelected() {
        val sel = uiState.value.selection
        if (sel.isEmpty()) { _message.value = "请先选择主机"; return }
        val list = uiState.value.connections.map { it.connection }.filter { it.id in sel }
        if (list.isEmpty()) return
        probeJob?.cancel()
        probeJob = viewModelScope.launch {
            _probing.value = true
            try {
                val sem = Semaphore(4)
                coroutineScope {
                    list.map { c -> async { sem.withPermit { probeOne(c) } } }.awaitAll()
                }
            } finally {
                _probing.value = false
            }
        }
    }

    fun cancelProbe() {
        probeJob?.cancel()
        _probing.value = false
    }

    private suspend fun probeOne(c: ConnectionEntity) {
        val config = runCatching { configFactory.build(c) }.getOrNull()
        val kind = when {
            config == null -> ProbeKind.DIRECT
            config.jumpChain.isNotEmpty() -> ProbeKind.JUMP
            config.proxy != null -> ProbeKind.PROXY
            else -> ProbeKind.DIRECT
        }
        val ms = withContext(Dispatchers.IO) {
            if (kind == ProbeKind.DIRECT) {
                HostProbe.probe(c.host, c.port, 2_500)
            } else {
                runCatching { JschEngine().probeHandshake(config!!, HostKeyVerifier { true }, 6_000) }.getOrNull()
            }
        }
        statuses.update {
            it + (c.id to HostStatus(online = ms != null, latencyMs = ms, checkedAt = System.currentTimeMillis(), kind = kind))
        }
    }

    fun clearMessage() { _message.value = null }
}
