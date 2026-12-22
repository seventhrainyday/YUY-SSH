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
