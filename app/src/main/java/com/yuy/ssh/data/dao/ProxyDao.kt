package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.yuy.ssh.data.entity.ProxyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProxyDao {
    @Query("SELECT * FROM proxies ORDER BY name ASC")
    fun observeAll(): Flow<List<ProxyEntity>>

    @Query("SELECT * FROM proxies WHERE id = :id")
    suspend fun getById(id: Long): ProxyEntity?

    @Insert
    suspend fun insert(proxy: ProxyEntity): Long

    @Update
    suspend fun update(proxy: ProxyEntity)

    @Delete
    suspend fun delete(proxy: ProxyEntity)

    @Query("DELETE FROM proxies")
    suspend fun clearAll()
}
