package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.yuy.ssh.data.entity.KnownHostEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface KnownHostDao {
    @Query("SELECT * FROM known_hosts WHERE host = :host AND port = :port AND keyType = :keyType")
    suspend fun find(host: String, port: Int, keyType: String): KnownHostEntity?

    @Query("SELECT * FROM known_hosts WHERE host = :host AND port = :port LIMIT 1")
    suspend fun findAny(host: String, port: Int): KnownHostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: KnownHostEntity)

    @Query("SELECT * FROM known_hosts ORDER BY host ASC")
    fun observeAll(): Flow<List<KnownHostEntity>>

    @Query("DELETE FROM known_hosts WHERE host = :host AND port = :port AND keyType = :keyType")
    suspend fun delete(host: String, port: Int, keyType: String)

    @Query("DELETE FROM known_hosts")
    suspend fun clearAll()
}
