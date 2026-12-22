package com.yuy.ssh.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** A saved command snippet, optionally grouped by [category]. */
@Entity(tableName = "snippets")
data class SnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String = "",
    val title: String,
    val command: String,
    val sortOrder: Int = 0,
    /** Send automatically after login (only if the command has no {{vars}} and is not dangerous). */
    @ColumnInfo(defaultValue = "0") val autoRun: Boolean = false,
)
