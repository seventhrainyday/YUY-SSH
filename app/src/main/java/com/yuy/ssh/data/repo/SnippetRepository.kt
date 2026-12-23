package com.yuy.ssh.data.repo

import com.yuy.ssh.data.dao.SnippetDao
import com.yuy.ssh.data.entity.SnippetEntity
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

    /** 6B 同步：清空（配合全量替换导入）。 */
    suspend fun clearAll() = dao.clearAll()
}
