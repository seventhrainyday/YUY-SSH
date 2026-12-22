package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.yuy.ssh.data.entity.SecretEntity

@Dao
interface SecretDao {
    @Query("SELECT * FROM secrets WHERE alias = :alias")
    suspend fun get(alias: String): SecretEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(secret: SecretEntity)

    @Query("DELETE FROM secrets WHERE alias = :alias")
    suspend fun delete(alias: String)

    @Query("SELECT alias FROM secrets")
    suspend fun allAliases(): List<String>
}
