package org.onebusaway.android.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `alerts` (`id` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `alerts_new` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL DEFAULT '',
                `description` TEXT NOT NULL DEFAULT '',
                `url` TEXT NOT NULL DEFAULT '',
                `timestamp` INTEGER NOT NULL DEFAULT 0,
                `regionId` TEXT NOT NULL DEFAULT '',
                `isRead` INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(`id`)
            )
        """.trimIndent())
        db.execSQL("INSERT INTO `alerts_new` (`id`) SELECT `id` FROM `alerts`")
        db.execSQL("DROP TABLE `alerts`")
        db.execSQL("ALTER TABLE `alerts_new` RENAME TO `alerts`")
    }
}
