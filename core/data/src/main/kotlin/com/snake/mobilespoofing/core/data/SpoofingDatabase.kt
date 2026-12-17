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
    ],
    version = 2,
    exportSchema = true,
)
abstract class SpoofingDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao

    abstract fun scenarioDao(): ScenarioDao

    abstract fun runRecordDao(): RunRecordDao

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

        fun create(context: Context): SpoofingDatabase {
            return Room.databaseBuilder(
                context,
                SpoofingDatabase::class.java,
                "spoofing.db",
            ).addMigrations(MIGRATION_1_2).build()
        }
    }
}
