package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.ConnectionJumpCrossRef
import com.yuy.ssh.data.entity.ConnectionTagCrossRef
import com.yuy.ssh.data.model.ConnectionWithTags
import kotlinx.coroutines.flow.Flow

@Dao
interface ConnectionDao {

    @Transaction
    @Query("SELECT * FROM connections ORDER BY isFavorite DESC, COALESCE(lastUsedAt, 0) DESC, name ASC")
    fun observeAll(): Flow<List<ConnectionWithTags>>

    @Transaction
    @Query("SELECT * FROM connections WHERE id = :id")
    suspend fun getById(id: Long): ConnectionWithTags?

    @Insert
    suspend fun insert(connection: ConnectionEntity): Long

    @Update
    suspend fun update(connection: ConnectionEntity)

    @Delete
    suspend fun delete(connection: ConnectionEntity)

    @Query("DELETE FROM connections WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** 6B 同步：清空（配合全量替换导入）。 */
    @Query("DELETE FROM connections")
    suspend fun clearAll()

    @Query("UPDATE connections SET isFavorite = :fav, updatedAt = :now WHERE id = :id")
    suspend fun setFavorite(id: Long, fav: Boolean, now: Long)

    @Query("UPDATE connections SET lastUsedAt = :now WHERE id = :id")
    suspend fun touchLastUsed(id: Long, now: Long)

    // ---- 1.13 手动排序（拖拽） ----
    @Query("UPDATE connections SET sortOrder = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Int)

    @Query("UPDATE connections SET sortOrder = :order, groupId = :groupId, updatedAt = :now WHERE id = :id")
    suspend fun setSortOrderAndGroup(id: Long, order: Int, groupId: Long?, now: Long)

    @Query("SELECT * FROM connections ORDER BY sortOrder ASC, name ASC")
    suspend fun allForOrder(): List<ConnectionEntity>

    /** 5D widget: favorites first, then most-recently-used, capped. */
    @Query("SELECT * FROM connections ORDER BY isFavorite DESC, COALESCE(lastUsedAt, 0) DESC, name ASC LIMIT :limit")
    suspend fun topHostsForWidget(limit: Int): List<ConnectionEntity>

    @Query("UPDATE connections SET identityId = :identityId, updatedAt = :now WHERE id = :id")
    suspend fun setIdentity(id: Long, identityId: Long?, now: Long)

    @Query("UPDATE connections SET authIdentityId = :authIdentityId, updatedAt = :now WHERE id = :id")
    suspend fun setAuthIdentity(id: Long, authIdentityId: Long?, now: Long)

    // ---- tag links ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagRefs(refs: List<ConnectionTagCrossRef>)

    @Query("DELETE FROM connection_tags WHERE connectionId = :connectionId")
    suspend fun clearTagRefs(connectionId: Long)

    // ---- jump chain ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJumpRefs(refs: List<ConnectionJumpCrossRef>)

    @Query("DELETE FROM connection_jumps WHERE connectionId = :connectionId")
    suspend fun clearJumpRefs(connectionId: Long)

    @Query("SELECT jumpConnectionId FROM connection_jumps WHERE connectionId = :connectionId ORDER BY sortOrder ASC")
    suspend fun getJumpIds(connectionId: Long): List<Long>
}
