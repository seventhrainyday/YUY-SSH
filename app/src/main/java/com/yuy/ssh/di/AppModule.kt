package com.yuy.ssh.di

import android.content.Context
import androidx.room.Room
import com.yuy.ssh.data.crypto.Cipher
import com.yuy.ssh.data.crypto.KeystoreCipher
import com.yuy.ssh.data.crypto.SecretsStore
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
import com.yuy.ssh.data.db.AppDatabase
import com.yuy.ssh.data.db.MIGRATION_4_5
import com.yuy.ssh.data.db.MIGRATION_5_6
import com.yuy.ssh.data.db.MIGRATION_6_7
import com.yuy.ssh.data.db.MIGRATION_7_8
import com.yuy.ssh.data.db.MIGRATION_8_9
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
            .build()

    @Provides fun provideConnectionDao(db: AppDatabase): ConnectionDao = db.connectionDao()
    @Provides fun provideGroupDao(db: AppDatabase): GroupDao = db.groupDao()
    @Provides fun provideTagDao(db: AppDatabase): TagDao = db.tagDao()
    @Provides fun provideProxyDao(db: AppDatabase): ProxyDao = db.proxyDao()
    @Provides fun provideSecretDao(db: AppDatabase): SecretDao = db.secretDao()
    @Provides fun provideKnownHostDao(db: AppDatabase): KnownHostDao = db.knownHostDao()
    @Provides fun provideSnippetDao(db: AppDatabase): SnippetDao = db.snippetDao()
    @Provides fun providePortForwardDao(db: AppDatabase): PortForwardDao = db.portForwardDao()
    @Provides fun provideIdentityDao(db: AppDatabase): IdentityDao = db.identityDao()
    @Provides fun provideAuthDao(db: AppDatabase): AuthDao = db.authDao()

    @Provides
    @Singleton
    fun provideSyncStorage(@ApplicationContext context: Context): com.yuy.ssh.sync.SyncStorage =
        com.yuy.ssh.sync.SyncStorage(
            prefs = context.getSharedPreferences("yuy_sync", Context.MODE_PRIVATE),
            baseFile = java.io.File(context.filesDir, "sync-base.enc"),
        )

    @Provides
    @Singleton
    fun provideCipher(): Cipher = KeystoreCipher()

    @Provides
    @Singleton
    fun provideSecretsStore(dao: SecretDao, cipher: Cipher): SecretsStore = SecretsStore(dao, cipher)
}
