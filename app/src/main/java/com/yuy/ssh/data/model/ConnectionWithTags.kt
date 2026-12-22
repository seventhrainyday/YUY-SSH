package com.yuy.ssh.data.model

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.ConnectionTagCrossRef
import com.yuy.ssh.data.entity.TagEntity

/** A connection together with its tags (resolved through the junction table). */
data class ConnectionWithTags(
    @Embedded val connection: ConnectionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ConnectionTagCrossRef::class,
            parentColumn = "connectionId",
            entityColumn = "tagId",
        ),
    )
    val tags: List<TagEntity>,
)
