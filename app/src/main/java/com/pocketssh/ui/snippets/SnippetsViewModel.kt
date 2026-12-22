package com.pocketssh.ui.snippets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketssh.data.entity.SnippetEntity
import com.pocketssh.data.repo.SnippetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SnippetsViewModel @Inject constructor(
    private val repo: SnippetRepository,
) : ViewModel() {

    val snippets: StateFlow<List<SnippetEntity>> = repo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(snippet: SnippetEntity) = viewModelScope.launch { repo.save(snippet) }
    fun delete(snippet: SnippetEntity) = viewModelScope.launch { repo.delete(snippet) }
}
