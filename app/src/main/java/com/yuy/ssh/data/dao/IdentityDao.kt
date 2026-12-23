package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.yuy.ssh.data.entity.IdentityEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IdentityDao {
    @Query("SELECT * FROM identities ORDER BY name ASC")
    fun observeAll(): Flow<List<IdentityEntity>>

    @Query("SELECT * FROM identities WHERE id = :id")
    suspend fun getById(id: Long): IdentityEntity?

    @Query("SELECT * FROM identities")
    suspend fun getAll(): List<IdentityEntity>

    @Insert
    suspend fun insert(e: IdentityEntity): Long

    @Update
    suspend fun update(e: IdentityEntity)

    @Query("DELETE FROM identities WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM identities")
    suspend fun clearAll()
}
