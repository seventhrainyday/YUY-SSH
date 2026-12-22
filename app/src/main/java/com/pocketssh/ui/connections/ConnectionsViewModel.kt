package com.pocketssh.ui.connections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketssh.data.entity.GroupEntity
import com.pocketssh.data.model.ConnectionWithTags
import com.pocketssh.data.repo.ConnectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConnectionsUiState(
    val connections: List<ConnectionWithTags> = emptyList(),
    val groups: List<GroupEntity> = emptyList(),
    val query: String = "",
    val groupFilterId: Long? = null,
    val favoritesOnly: Boolean = false,
    val totalCount: Int = 0,
)

@HiltViewModel
class ConnectionsViewModel @Inject constructor(
    private val repo: ConnectionRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val groupFilterId = MutableStateFlow<Long?>(null)
    private val favoritesOnly = MutableStateFlow(false)

    val uiState: StateFlow<ConnectionsUiState> = combine(
        repo.observeConnections(),
        repo.observeGroups(),
        query,
        groupFilterId,
        favoritesOnly,
    ) { conns, groups, q, gf, fav ->
        val filtered = conns.filter { cw ->
            val c = cw.connection
            val matchesQuery = q.isBlank() ||
                listOf(c.name, c.host, c.username, c.vendor, c.region, c.notes)
                    .any { it.contains(q, ignoreCase = true) } ||
                cw.tags.any { it.name.contains(q, ignoreCase = true) }
            val matchesGroup = gf == null || c.groupId == gf
            val matchesFavorite = !fav || c.isFavorite
            matchesQuery && matchesGroup && matchesFavorite
        }
        ConnectionsUiState(
            connections = filtered,
            groups = groups,
            query = q,
            groupFilterId = gf,
            favoritesOnly = fav,
            totalCount = conns.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectionsUiState())

    fun onQueryChange(value: String) { query.value = value }
    fun onGroupFilter(id: Long?) { groupFilterId.value = id }
    fun onToggleFavoritesOnly() { favoritesOnly.value = !favoritesOnly.value }

    fun toggleFavorite(cw: ConnectionWithTags) = viewModelScope.launch {
        repo.setFavorite(cw.connection.id, !cw.connection.isFavorite)
    }

    fun onConnectionOpened(id: Long) = viewModelScope.launch {
        repo.touchLastUsed(id)
    }

    fun delete(id: Long) = viewModelScope.launch {
        repo.deleteConnection(id)
    }
}
