package com.pocketssh.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.pocketssh.data.dao.ConnectionDao
import com.pocketssh.data.dao.GroupDao
import com.pocketssh.data.dao.KnownHostDao
import com.pocketssh.data.dao.PortForwardDao
import com.pocketssh.data.dao.ProxyDao
import com.pocketssh.data.dao.SecretDao
import com.pocketssh.data.dao.SnippetDao
import com.pocketssh.data.dao.TagDao
import com.pocketssh.data.entity.ConnectionEntity
import com.pocketssh.data.entity.ConnectionJumpCrossRef
import com.pocketssh.data.entity.ConnectionTagCrossRef
import com.pocketssh.data.entity.GroupEntity
import com.pocketssh.data.entity.KnownHostEntity
import com.pocketssh.data.entity.PortForwardEntity
import com.pocketssh.data.entity.ProxyEntity
import com.pocketssh.data.entity.SecretEntity
import com.pocketssh.data.entity.SnippetEntity
import com.pocketssh.data.entity.TagEntity

@Database(
    entities = [
        ConnectionEntity::class,
        GroupEntity::class,
        TagEntity::class,
        ConnectionTagCrossRef::class,
        ConnectionJumpCrossRef::class,
        ProxyEntity::class,
        SecretEntity::class,
        KnownHostEntity::class,
        SnippetEntity::class,
        PortForwardEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun connectionDao(): ConnectionDao
    abstract fun groupDao(): GroupDao
    abstract fun tagDao(): TagDao
    abstract fun proxyDao(): ProxyDao
    abstract fun secretDao(): SecretDao
    abstract fun knownHostDao(): KnownHostDao
    abstract fun snippetDao(): SnippetDao
    abstract fun portForwardDao(): PortForwardDao

    companion object {
        const val NAME = "pocketssh.db"
    }
}
