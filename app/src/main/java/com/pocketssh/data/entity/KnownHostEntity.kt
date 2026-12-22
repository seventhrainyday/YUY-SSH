package com.pocketssh.data.entity

import androidx.room.Entity

/** Trusted host key fingerprint (TOFU store). Keyed by host+port+keyType. */
@Entity(
    tableName = "known_hosts",
    primaryKeys = ["host", "port", "keyType"],
)
data class KnownHostEntity(
    val host: String,
    val port: Int,
    val keyType: String,
    val sha256Fingerprint: String,
    val addedAt: Long,
)
