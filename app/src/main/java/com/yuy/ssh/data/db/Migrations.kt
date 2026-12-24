package com.yuy.ssh.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v4 -> v5: adds the `identities` table (reusable SSH keys) and a nullable
 * `connections.identityId` column. Existing connections/credentials are preserved.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `identities` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`keyType` TEXT NOT NULL, " +
                "`publicKey` TEXT NOT NULL, " +
                "`fingerprint` TEXT NOT NULL, " +
                "`secretAlias` TEXT, " +
                "`passphraseAlias` TEXT, " +
                "`comment` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL("ALTER TABLE `connections` ADD COLUMN `identityId` INTEGER")
    }
}

/**
 * v5 -> v6: snippets.autoRun (auto-run after login) and connections.autoRunSnippets
 * (per-connection switch). Both default to 0 (off).
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `snippets` ADD COLUMN `autoRun` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `connections` ADD COLUMN `autoRunSnippets` INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v6 -> v7 (6A 认证中心): auth_identities (身份) / certificates (证书) / password_entries (密码条目)
 * + connections.authIdentityId（可选，引用身份）。存量数据不动。
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `auth_identities` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `username` TEXT NOT NULL, `method` TEXT NOT NULL, " +
                "`keyId` INTEGER, `certId` INTEGER, `passwordId` INTEGER, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `certificates` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `certPublicKey` TEXT NOT NULL, `keyId` INTEGER, " +
                "`keyType` TEXT NOT NULL, `principals` TEXT NOT NULL, " +
                "`validAfter` INTEGER NOT NULL, `validBefore` INTEGER NOT NULL, " +
                "`fingerprint` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `password_entries` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `username` TEXT NOT NULL, `secretAlias` TEXT, " +
                "`note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL("ALTER TABLE `connections` ADD COLUMN `authIdentityId` INTEGER")
    }
}

/**
 * v7 -> v8 (6C): connections.agentForwarding（SSH Agent 转发开关，默认 0）。
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `connections` ADD COLUMN `agentForwarding` INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v8 -> v9（1.13）：connections.sortOrder（手动排序）。groups.sortOrder 已有（3a 起）。
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `connections` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
    }
}
