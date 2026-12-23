package com.yuy.ssh.ui.snippets

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.data.settings.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SnippetsViewModel @Inject constructor(
    private val repo: SnippetRepository,
    private val appSettings: AppSettings,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    val snippets: StateFlow<List<SnippetEntity>> = repo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<Set<Long>> = appSettings.favoriteSnippets

    fun toggleFavorite(id: Long) {
        appSettings.toggleFavoriteSnippet(id)
        refreshWidget()
    }

    fun save(snippet: SnippetEntity) = viewModelScope.launch {
        repo.save(snippet)
        refreshWidget()
    }

    fun delete(snippet: SnippetEntity) = viewModelScope.launch {
        repo.delete(snippet)
        refreshWidget()
    }

    /** 6D：小部件里有片段，片段增删/改收藏后刷新小部件。 */
    private fun refreshWidget() {
        viewModelScope.launch { com.yuy.ssh.widget.HostsWidgetUpdater.refresh(appContext) }
    }
}
