package com.pocketssh.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ProxyType { SOCKS5, HTTP }

/** A reusable proxy endpoint. Password (if any) lives in `secrets` via [passwordAlias]. */
@Entity(tableName = "proxies")
data class ProxyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: ProxyType = ProxyType.SOCKS5,
    val host: String = "",
    val port: Int = 1080,
    val username: String = "",
    val passwordAlias: String? = null,
)
