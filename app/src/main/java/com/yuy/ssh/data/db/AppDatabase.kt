package com.yuy.ssh.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yuy.ssh.data.dao.AuthDao
import com.yuy.ssh.data.dao.ConnectionDao
import com.yuy.ssh.data.dao.GroupDao
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.dao.KnownHostDao
import com.yuy.ssh.data.dao.PortForwardDao
import com.yuy.ssh.data.dao.ProxyDao
import com.yuy.ssh.data.dao.SecretDao
import com.yuy.ssh.data.dao.SnippetDao
import com.yuy.ssh.data.dao.TagDao
import com.yuy.ssh.data.entity.AuthIdentityEntity
import com.yuy.ssh.data.entity.CertificateEntity
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.ConnectionJumpCrossRef
import com.yuy.ssh.data.entity.ConnectionTagCrossRef
import com.yuy.ssh.data.entity.GroupEntity
import com.yuy.ssh.data.entity.IdentityEntity
import com.yuy.ssh.data.entity.KnownHostEntity
import com.yuy.ssh.data.entity.PasswordEntryEntity
import com.yuy.ssh.data.entity.PortForwardEntity
import com.yuy.ssh.data.entity.ProxyEntity
import com.yuy.ssh.data.entity.SecretEntity
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.data.entity.TagEntity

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
        IdentityEntity::class,
        AuthIdentityEntity::class,
        CertificateEntity::class,
        PasswordEntryEntity::class,
    ],
    version = 7,
    exportSchema = true,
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
    abstract fun identityDao(): IdentityDao
    abstract fun authDao(): AuthDao

    companion object {
        const val NAME = "yuy-ssh.db"
    }
}
