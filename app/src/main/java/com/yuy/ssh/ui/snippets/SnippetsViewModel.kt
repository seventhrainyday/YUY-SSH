package com.yuy.ssh.ui.snippets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.data.settings.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SnippetsViewModel @Inject constructor(
    private val repo: SnippetRepository,
    private val appSettings: AppSettings,
) : ViewModel() {

    val snippets: StateFlow<List<SnippetEntity>> = repo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<Set<Long>> = appSettings.favoriteSnippets

    fun toggleFavorite(id: Long) = appSettings.toggleFavoriteSnippet(id)

    fun save(snippet: SnippetEntity) = viewModelScope.launch { repo.save(snippet) }
    fun delete(snippet: SnippetEntity) = viewModelScope.launch { repo.delete(snippet) }
}
