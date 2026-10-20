package com.koreansignswipe.data.storage

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

/**
 * Open-helper factory that keeps a damaged database file. SQLite's default corruption callback
 * deletes the file, after which Room silently creates an empty database that reads like a first
 * install. Here corruption only surfaces as an error, which the store reports as CORRUPTED.
 * Data-loss recovery is also turned off.
 */
class NonDestructiveCorruptionGuard(
    private val delegate: SupportSQLiteOpenHelper.Factory = FrameworkSQLiteOpenHelperFactory(),
) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val original = configuration.callback
        val keepFile = object : SupportSQLiteOpenHelper.Callback(original.version) {
            override fun onConfigure(db: SupportSQLiteDatabase) = original.onConfigure(db)
            override fun onCreate(db: SupportSQLiteDatabase) = original.onCreate(db)
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                original.onUpgrade(db, oldVersion, newVersion)
            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                original.onDowngrade(db, oldVersion, newVersion)
            override fun onOpen(db: SupportSQLiteDatabase) = original.onOpen(db)
            override fun onCorruption(db: SupportSQLiteDatabase) = Unit
        }
        return delegate.create(SupportSQLiteOpenHelper.Configuration(
            configuration.context, configuration.name, keepFile,
            configuration.useNoBackupDirectory, allowDataLossOnRecovery = false,
        ))
    }
}
