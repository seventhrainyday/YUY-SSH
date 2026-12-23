package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.yuy.ssh.data.entity.SnippetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SnippetDao {
    @Query("SELECT * FROM snippets ORDER BY category ASC, sortOrder ASC, title ASC")
    fun observeAll(): Flow<List<SnippetEntity>>

    @Insert
    suspend fun insert(snippet: SnippetEntity): Long

    @Update
    suspend fun update(snippet: SnippetEntity)

    @Delete
    suspend fun delete(snippet: SnippetEntity)

    @Query("DELETE FROM snippets")
    suspend fun clearAll()
}
