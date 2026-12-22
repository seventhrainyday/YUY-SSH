package com.yuy.ssh.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A reusable SSH key ("identity"). The private key (and optional passphrase) are
 * stored encrypted in the secrets table via [secretAlias] / [passphraseAlias].
 */
@Entity(tableName = "identities")
data class IdentityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val keyType: String = "",
    val publicKey: String = "",
    val fingerprint: String = "",
    val secretAlias: String? = null,
    val passphraseAlias: String? = null,
    val comment: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)
