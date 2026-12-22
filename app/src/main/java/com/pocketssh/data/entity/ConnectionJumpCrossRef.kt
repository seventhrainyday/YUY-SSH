package com.pocketssh.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Ordered ProxyJump chain for a connection: jump through [jumpConnectionId] rows
 * in ascending [sortOrder] before reaching the target.
 */
@Entity(
    tableName = "connection_jumps",
    primaryKeys = ["connectionId", "jumpConnectionId"],
    foreignKeys = [
        ForeignKey(
            entity = ConnectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["connectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("jumpConnectionId")],
)
data class ConnectionJumpCrossRef(
    val connectionId: Long,
    val jumpConnectionId: Long,
    val sortOrder: Int,
)
