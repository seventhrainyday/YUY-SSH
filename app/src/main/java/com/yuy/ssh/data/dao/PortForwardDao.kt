package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.yuy.ssh.data.entity.PortForwardEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PortForwardDao {
    @Query("SELECT * FROM port_forwards WHERE connectionId = :connectionId ORDER BY id ASC")
    fun observeByConnection(connectionId: Long): Flow<List<PortForwardEntity>>

    @Query("SELECT * FROM port_forwards WHERE connectionId = :connectionId AND autoStart = 1")
    suspend fun getAutoStart(connectionId: Long): List<PortForwardEntity>

    @Query("SELECT * FROM port_forwards")
    suspend fun getAll(): List<PortForwardEntity>

    @Query("SELECT * FROM port_forwards")
    fun observeAll(): Flow<List<PortForwardEntity>>

    @Insert
    suspend fun insert(forward: PortForwardEntity): Long

    @Update
    suspend fun update(forward: PortForwardEntity)

    @Delete
    suspend fun delete(forward: PortForwardEntity)

    @Query("DELETE FROM port_forwards")
    suspend fun clearAll()
}
