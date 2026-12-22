package com.pocketssh.di

import android.content.Context
import androidx.room.Room
import com.pocketssh.data.crypto.Cipher
import com.pocketssh.data.crypto.KeystoreCipher
import com.pocketssh.data.crypto.SecretsStore
import com.pocketssh.data.dao.ConnectionDao
import com.pocketssh.data.dao.GroupDao
import com.pocketssh.data.dao.KnownHostDao
import com.pocketssh.data.dao.PortForwardDao
import com.pocketssh.data.dao.ProxyDao
import com.pocketssh.data.dao.SecretDao
import com.pocketssh.data.dao.SnippetDao
import com.pocketssh.data.dao.TagDao
import com.pocketssh.data.db.AppDatabase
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
            .fallbackToDestructiveMigration()
            .build()

    @Provides fun provideConnectionDao(db: AppDatabase): ConnectionDao = db.connectionDao()
    @Provides fun provideGroupDao(db: AppDatabase): GroupDao = db.groupDao()
    @Provides fun provideTagDao(db: AppDatabase): TagDao = db.tagDao()
    @Provides fun provideProxyDao(db: AppDatabase): ProxyDao = db.proxyDao()
    @Provides fun provideSecretDao(db: AppDatabase): SecretDao = db.secretDao()
    @Provides fun provideKnownHostDao(db: AppDatabase): KnownHostDao = db.knownHostDao()
    @Provides fun provideSnippetDao(db: AppDatabase): SnippetDao = db.snippetDao()
    @Provides fun providePortForwardDao(db: AppDatabase): PortForwardDao = db.portForwardDao()

    @Provides
    @Singleton
    fun provideCipher(): Cipher = KeystoreCipher()

    @Provides
    @Singleton
    fun provideSecretsStore(dao: SecretDao, cipher: Cipher): SecretsStore = SecretsStore(dao, cipher)
}
