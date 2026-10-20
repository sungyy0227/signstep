package com.koreansignswipe.data.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.security.MessageDigest

/** File-backed test databases (not in-memory), so journaling, corruption and reopen are real. */
internal class TestDatabases(private val prefix: String) {
    val context: Context = ApplicationProvider.getApplicationContext()
    private val opened = mutableListOf<Pair<String, SignSwipeDatabase>>()
    private var counter = 0

    fun fresh(): Pair<String, SignSwipeDatabase> {
        val name = "$prefix-${counter++}.db"
        context.deleteDatabase(name)
        return name to reopen(name)
    }

    fun reopen(name: String): SignSwipeDatabase = SignSwipeDatabase.open(context, name).also { opened += name to it }

    fun file(name: String): File = context.getDatabasePath(name)

    fun closeAll() {
        opened.forEach { (name, db) -> db.close(); context.deleteDatabase(name) }
        opened.clear()
    }
}

internal fun File.sha256(): String = MessageDigest.getInstance("SHA-256").digest(readBytes()).joinToString("") { "%02x".format(it) }
