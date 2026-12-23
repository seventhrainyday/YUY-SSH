package com.yuy.ssh.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 6A 认证中心：身份的三种认证方式（Termius Keychain 对齐）。 */
enum class AuthMethod { PASSWORD, KEY, CERT }

/**
 * 身份（Termius "identity"）：名称 + 用户名 + 认证方式，可被多台主机引用。
 * 认证方式指向三类条目之一：密码条目 / 密钥（identities 表）/ 证书（certificates 表）。
 */
@Entity(tableName = "auth_identities")
data class AuthIdentityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val username: String = "",
    val method: AuthMethod = AuthMethod.KEY,
    val keyId: Long? = null,
    val certId: Long? = null,
    val passwordId: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * 证书：`*-cert.pub` 公钥证书 + 与之配对的私钥（keyId → identities.id）。
 * 有效期来自 OpenSSH cert 的 valid_after / valid_before（Unix 秒）。
 */
@Entity(tableName = "certificates")
data class CertificateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val certPublicKey: String,
    val keyId: Long? = null,
    val keyType: String = "",
    val principals: String = "",
    val validAfter: Long = 0,
    val validBefore: Long = 0,
    val fingerprint: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

/** 密码条目：可被身份引用；密文存 secrets 表（secretAlias）。 */
@Entity(tableName = "password_entries")
data class PasswordEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val username: String = "",
    val secretAlias: String? = null,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)
