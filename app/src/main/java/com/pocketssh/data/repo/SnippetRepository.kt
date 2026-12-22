package com.pocketssh.data.repo

import com.pocketssh.data.dao.SnippetDao
import com.pocketssh.data.entity.SnippetEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SnippetRepository @Inject constructor(
    private val dao: SnippetDao,
) {
    fun observeAll(): Flow<List<SnippetEntity>> = dao.observeAll()

    suspend fun save(snippet: SnippetEntity): Long =
        if (snippet.id == 0L) dao.insert(snippet) else {
            dao.update(snippet)
            snippet.id
        }

    suspend fun delete(snippet: SnippetEntity) = dao.delete(snippet)
}
