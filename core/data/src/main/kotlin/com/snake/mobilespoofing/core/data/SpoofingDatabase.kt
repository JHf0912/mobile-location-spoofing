package com.snake.mobilespoofing.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FavoriteLocationEntity::class,
        ScenarioEntity::class,
        RunRecordEntity::class,
        ChatConversationEntity::class,
        ChatMessageEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class SpoofingDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao

    abstract fun scenarioDao(): ScenarioDao

    abstract fun runRecordDao(): RunRecordDao

    abstract fun chatDao(): ChatDao

    companion object {
        /**
         * Adds the course-project tables on top of the v1 schema. The column definitions mirror
         * Room's expected schema for [ScenarioEntity] and [RunRecordEntity] exactly (same names,
         * affinities and nullability, so the generated `2.json` stays the source of truth); the
         * existing `favorite_locations` table is untouched and its rows survive the upgrade.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scenarios` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`mode` TEXT NOT NULL, " +
                        "`waypoints_json` TEXT NOT NULL, " +
                        "`speed_name` TEXT, " +
                        "`end_behavior` TEXT, " +
                        "`source` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `run_records` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`scenario_name` TEXT NOT NULL, " +
                        "`mode` TEXT NOT NULL, " +
                        "`started_at` INTEGER NOT NULL, " +
                        "`ended_at` INTEGER NOT NULL, " +
                        "`duration_ms` INTEGER NOT NULL, " +
                        "`outcome` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL)",
                )
            }
        }

        /**
         * Adds the chat tab's conversation/message tables. The column and constraint definitions
         * mirror Room's expected schema for [ChatConversationEntity] and [ChatMessageEntity]
         * exactly (see `3.json`); the pre-existing tables are untouched and their rows survive.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_conversations` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_messages` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`conversation_id` INTEGER NOT NULL, " +
                        "`role` TEXT NOT NULL, " +
                        "`content` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`conversation_id`) REFERENCES `chat_conversations`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chat_messages_conversation_id` " +
                        "ON `chat_messages` (`conversation_id`)",
                )
            }
        }

        /**
         * Extends the two pre-existing tables in place for the borrowed features: a per-scenario
         * speed multiplier / stops JSON on `scenarios`, and an optional group name on
         * `favorite_locations`. The column definitions mirror Room's expected v4 schema
         * (`4.json`) exactly; old rows keep their data and pick up the defaults (1.0, NULL, '').
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `scenarios` ADD COLUMN `speed_multiplier` REAL NOT NULL DEFAULT 1.0",
                )
                db.execSQL(
                    "ALTER TABLE `scenarios` ADD COLUMN `stops_json` TEXT",
                )
                db.execSQL(
                    "ALTER TABLE `favorite_locations` ADD COLUMN `group_name` TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        /**
         * Adds the nullable chat-message attachment payload (`5.json`). The column is optional
         * with a NULL default, so old messages are untouched and read back `attachmentsJson == null`.
         */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `chat_messages` ADD COLUMN `attachments_json` TEXT",
                )
            }
        }

        fun create(context: Context): SpoofingDatabase {
            return Room.databaseBuilder(
                context,
                SpoofingDatabase::class.java,
                "spoofing.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        }
    }
}
