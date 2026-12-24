package com.yuy.ssh.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class AuthType { PASSWORD, PRIVATE_KEY, KEYBOARD_INTERACTIVE, NONE }

/**
 * A saved SSH target. Credentials are NOT stored here — only a [credentialAlias]
 * pointing at an encrypted row in the `secrets` table (see SecretsStore).
 */
@Entity(tableName = "connections")
data class ConnectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String = "",
    val authType: AuthType = AuthType.PASSWORD,
    val credentialAlias: String? = null,
    val proxyId: Long? = null,
    val identityId: Long? = null,
    /** 6A 认证中心：引用的身份（AuthIdentityEntity.id）；非空时优先于 username/authType/credentialAlias。 */
    val authIdentityId: Long? = null,
    val postLoginCommand: String = "",
    val vendor: String = "",
    val region: String = "",
    val expireAt: Long? = null,
    val groupId: Long? = null,
    val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "0") val autoRunSnippets: Boolean = false,
    /** 6C：SSH Agent 转发（ForwardAgent）——远端可借用本机已加载的密钥。 */
    @ColumnInfo(defaultValue = "0") val agentForwarding: Boolean = false,
    /** 1.13：手动排序顺序（越小越前；「排序：手动」时生效；<0 或同值按名称）。 */
    @ColumnInfo(defaultValue = "0") val sortOrder: Int = 0,
    val lastUsedAt: Long? = null,
    val notes: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)
