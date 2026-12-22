package com.pocketssh.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ForwardType { LOCAL, REMOTE, DYNAMIC }

/**
 * A saved port-forwarding rule belonging to a connection.
 * - LOCAL:   listen on bindHost:bindPort locally, forward to destHost:destPort (via server)
 * - REMOTE:  listen on bindHost:bindPort on the server, forward to destHost:destPort (local side)
 * - DYNAMIC: local SOCKS5 proxy on bindHost:bindPort (dest fields unused)
 */
@Entity(
    tableName = "port_forwards",
    foreignKeys = [
        ForeignKey(
            entity = ConnectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["connectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("connectionId")],
)
data class PortForwardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val connectionId: Long,
    val type: ForwardType = ForwardType.LOCAL,
    val bindHost: String = "127.0.0.1",
    val bindPort: Int,
    val destHost: String = "",
    val destPort: Int = 0,
    val autoStart: Boolean = false,
)
