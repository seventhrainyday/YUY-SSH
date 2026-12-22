package com.yuy.ssh.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.dao.KnownHostDao
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.session.ForwardRuntime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ToolCounts(
    val snippets: Int = 0,
    val forwards: Int = 0,
    val forwardsRunning: Int = 0,
    val identities: Int = 0,
    val knownHosts: Int = 0,
    val proxies: Int = 0,
)

@HiltViewModel
class ToolsViewModel @Inject constructor(
    snippetRepository: SnippetRepository,
    portForwardRepository: PortForwardRepository,
    identityDao: IdentityDao,
    knownHostDao: KnownHostDao,
    connectionRepository: ConnectionRepository,
    forwardRuntime: ForwardRuntime,
) : ViewModel() {

    val counts: StateFlow<ToolCounts> = combine(
        snippetRepository.observeAll(),
        portForwardRepository.observeAll(),
        identityDao.observeAll(),
        knownHostDao.observeAll(),
        connectionRepository.observeProxies(),
    ) { sn, fw, ids, kh, px ->
        ToolCounts(
            snippets = sn.size,
            forwards = fw.size,
            identities = ids.size,
            knownHosts = kh.size,
            proxies = px.size,
        )
    }.combine(forwardRuntime.states) { c, st ->
        c.copy(forwardsRunning = st.values.count { it.running })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ToolCounts())
}
