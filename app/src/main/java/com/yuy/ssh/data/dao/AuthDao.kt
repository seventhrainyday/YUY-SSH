package com.yuy.ssh.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.yuy.ssh.data.entity.AuthIdentityEntity
import com.yuy.ssh.data.entity.CertificateEntity
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.PasswordEntryEntity
import kotlinx.coroutines.flow.Flow

/** 6A 认证中心：身份 / 证书 / 密码 三类条目 + 与主机的引用关系查询。 */
@Dao
interface AuthDao {
    // ---- 身份 ----
    @Query("SELECT * FROM auth_identities ORDER BY name ASC")
    fun observeIdentities(): Flow<List<AuthIdentityEntity>>

    @Query("SELECT * FROM auth_identities ORDER BY name ASC")
    suspend fun getIdentities(): List<AuthIdentityEntity>

    @Query("SELECT * FROM auth_identities WHERE id = :id")
    suspend fun getIdentity(id: Long): AuthIdentityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIdentity(e: AuthIdentityEntity): Long

    @Update
    suspend fun updateIdentity(e: AuthIdentityEntity)

    @Query("DELETE FROM auth_identities WHERE id = :id")
    suspend fun deleteIdentity(id: Long)

    @Query("SELECT * FROM password_entries ORDER BY name ASC")
    suspend fun getPasswords(): List<PasswordEntryEntity>

    @Query("DELETE FROM auth_identities")
    suspend fun clearIdentities()

    @Query("DELETE FROM certificates")
    suspend fun clearCertificates()

    @Query("DELETE FROM password_entries")
    suspend fun clearPasswords()

    @Query("SELECT COUNT(*) FROM connections WHERE authIdentityId = :id")
    suspend fun hostsUsingCount(id: Long): Int

    @Query("SELECT name FROM connections WHERE authIdentityId = :id ORDER BY name ASC")
    suspend fun hostsUsingNames(id: Long): List<String>

    @Query("SELECT * FROM connections WHERE authIdentityId = :id")
    suspend fun connectionsUsing(id: Long): List<ConnectionEntity>

    @Query("UPDATE connections SET authIdentityId = :identityId, updatedAt = :now WHERE id = :connectionId")
    suspend fun setConnectionIdentity(connectionId: Long, identityId: Long?, now: Long)

    // ---- 证书 ----
    @Query("SELECT * FROM certificates ORDER BY name ASC")
    fun observeCertificates(): Flow<List<CertificateEntity>>

    @Query("SELECT * FROM certificates WHERE id = :id")
    suspend fun getCertificate(id: Long): CertificateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCertificate(e: CertificateEntity): Long

    @Update
    suspend fun updateCertificate(e: CertificateEntity)

    @Query("DELETE FROM certificates WHERE id = :id")
    suspend fun deleteCertificate(id: Long)

    // ---- 密码 ----
    @Query("SELECT * FROM password_entries ORDER BY name ASC")
    fun observePasswords(): Flow<List<PasswordEntryEntity>>

    @Query("SELECT * FROM password_entries WHERE id = :id")
    suspend fun getPassword(id: Long): PasswordEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPassword(e: PasswordEntryEntity): Long

    @Update
    suspend fun updatePassword(e: PasswordEntryEntity)

    @Query("DELETE FROM password_entries WHERE id = :id")
    suspend fun deletePassword(id: Long)
}
