package com.koreansignswipe.data.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Schema v4 (v4 adds the persistent mission deck, FR-43~45). There is deliberately no destructive migration fallback: a missing migration or a
 * newer file is reported as a protected read error and the file is kept.
 */
@Database(
    entities = [LearningStateEntity::class, PreferencesEntity::class, CommandReceiptEntity::class, StudyHistoryEntity::class, MissionAttemptEntity::class, MissionEpochEntity::class, ShopInterpretationEntity::class, MissionDeckEntity::class],
    version = 4,
    exportSchema = true,
)
abstract class SignSwipeDatabase : RoomDatabase() {
    abstract fun deckDao(): MissionDeckDao
    abstract fun missionDao(): MissionAttemptDao
    abstract fun learningDao(): LearningDao
    abstract fun preferencesDao(): PreferencesDao
    abstract fun shopDao(): ShopInterpretationDao

    companion object {
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS mission_attempts (attemptId TEXT NOT NULL PRIMARY KEY, missionId TEXT NOT NULL, missionVersion TEXT NOT NULL, verdict TEXT NOT NULL, reason TEXT NOT NULL, policyVersion TEXT NOT NULL, modelVersion TEXT NOT NULL, completedAt INTEGER NOT NULL, localDate TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS mission_epoch (id INTEGER NOT NULL PRIMARY KEY, generation INTEGER NOT NULL)")
            }
        }
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS shop_interpretations (requestId TEXT NOT NULL PRIMARY KEY, status TEXT NOT NULL, categoryId TEXT NOT NULL, descriptionId TEXT NOT NULL, level TEXT NOT NULL, taxonomyVersion TEXT NOT NULL, modelVersion TEXT NOT NULL, savedAt INTEGER NOT NULL)")
            }
        }
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3,4) {
            override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS mission_deck (id INTEGER NOT NULL PRIMARY KEY, catalogVersion TEXT NOT NULL, orderJson TEXT NOT NULL, cursor INTEGER NOT NULL, currentMissionId TEXT, source TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
            }
        }
        const val NAME = "sign-swipe.db"

        fun open(context: Context, name: String = NAME): SignSwipeDatabase =
            Room.databaseBuilder(context.applicationContext, SignSwipeDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .openHelperFactory(NonDestructiveCorruptionGuard())
                .build()
    }
}
