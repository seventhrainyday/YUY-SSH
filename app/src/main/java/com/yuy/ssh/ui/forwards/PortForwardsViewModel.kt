package com.yuy.ssh.ui.forwards

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.entity.PortForwardEntity
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.session.ForwardRuntime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PortForwardsViewModel @Inject constructor(
    private val repo: PortForwardRepository,
    private val runtime: ForwardRuntime,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val connectionId: Long = savedStateHandle.get<Long>("connectionId") ?: 0L

    val forwards: StateFlow<List<PortForwardEntity>> = repo.observeByConnection(connectionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val states: StateFlow<Map<Long, ForwardRuntime.State>> = runtime.states

    fun toggle(forward: PortForwardEntity) = runtime.toggle(forward)

    fun save(forward: PortForwardEntity) = viewModelScope.launch { repo.save(forward) }
    fun delete(forward: PortForwardEntity) = viewModelScope.launch {
        runtime.forget(forward.id)
        repo.delete(forward)
    }

    fun newEntity(): PortForwardEntity = PortForwardEntity(connectionId = connectionId, bindPort = 0)
}
