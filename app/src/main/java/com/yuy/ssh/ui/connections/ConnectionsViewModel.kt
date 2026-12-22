package com.yuy.ssh.ui.connections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.GroupEntity
import com.yuy.ssh.data.model.ConnectionWithTags
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.ssh.HostProbe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

data class HostStatus(val online: Boolean? = null, val latencyMs: Long? = null, val checkedAt: Long = 0)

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
    val totalCount: Int = 0,
    val loading: Boolean = true,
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
) : ViewModel() {

    private val controls = MutableStateFlow(HostsControls())
    private val statuses = MutableStateFlow<Map<Long, HostStatus>>(emptyMap())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<ConnectionsUiState> = combine(
        repo.observeConnections(),
        repo.observeGroups(),
        controls,
        statuses,
    ) { conns, groups, ctl, st ->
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
            totalCount = conns.size,
            loading = false,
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

    // ---- online / latency probe ----
    fun probe(id: Long) {
        val c = uiState.value.connections.firstOrNull { it.connection.id == id }?.connection ?: return
        probeConnections(listOf(c))
    }

    fun probeSelected() {
        val sel = uiState.value.selection
        if (sel.isEmpty()) { _message.value = "请先选择主机"; return }
        probeConnections(uiState.value.connections.map { it.connection }.filter { it.id in sel })
    }

    private fun probeConnections(list: List<ConnectionEntity>) {
        if (list.isEmpty()) return
        viewModelScope.launch {
            val results = list.map { c -> async { c.id to HostProbe.probe(c.host, c.port) } }.awaitAll()
            val now = System.currentTimeMillis()
            statuses.update { cur ->
                cur + results.associate { (id, ms) -> id to HostStatus(online = ms != null, latencyMs = ms, checkedAt = now) }
            }
        }
    }

    fun clearMessage() { _message.value = null }
}
