package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.yuy.ssh.data.entity.GroupEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GroupDao {
    @Query("SELECT * FROM groups ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<GroupEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(group: GroupEntity): Long

    @Query("SELECT * FROM groups WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): GroupEntity?

    @Query("DELETE FROM groups")
    suspend fun clearAll()

    // ---- 1.13 分组顺序（拖拽） ----
    @Query("UPDATE groups SET sortOrder = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Int)

    @Query("SELECT * FROM groups ORDER BY sortOrder ASC, name ASC")
    suspend fun all(): List<GroupEntity>
}
