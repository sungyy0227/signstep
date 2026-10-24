package com.koreansignswipe.data.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Schema v1. There is deliberately no destructive migration fallback: a missing migration or a
 * newer file is reported as a protected read error and the file is kept.
 */
@Database(
    entities = [LearningStateEntity::class, PreferencesEntity::class, CommandReceiptEntity::class, StudyHistoryEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class SignSwipeDatabase : RoomDatabase() {
    abstract fun learningDao(): LearningDao
    abstract fun preferencesDao(): PreferencesDao

    companion object {
        const val NAME = "sign-swipe.db"

        fun open(context: Context, name: String = NAME): SignSwipeDatabase =
            Room.databaseBuilder(context.applicationContext, SignSwipeDatabase::class.java, name)
                .openHelperFactory(NonDestructiveCorruptionGuard())
                .build()
    }
}
