package com.koreansignswipe.data.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.StoreFailure
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * DB-12 with damage SQLite itself detects: the header page is intact, the table pages are not. SQLite's
 * default handler would delete such a file and Room would start empty, reading like a first install.
 */
@RunWith(AndroidJUnit4::class)
class CorruptDatabaseTest {
    private val databases = TestDatabases("corrupt")

    @After fun tearDown() = databases.closeAll()

    @Test fun corruptOpenPreservesOriginalFile() = runBlocking {
        val (name, db) = databases.fresh()
        val store = RoomLearningStore(db)
        store.commit(Scenario.start)
        var state = Scenario.started
        for ((index, card) in listOf(Scenario.g01, Scenario.g02).withIndex()) {
            val change = Scenario.classify("c$index", index + 1L, state, card, LearningStatus.KNOWN)
            store.commit(change)
            state = change.nextState
        }
        RoomPreferencesStore(db).completeOnboarding()
        db.close()

        val file = databases.file(name)
        listOf("-wal", "-shm", "-journal").forEach { File(file.path + it).delete() }
        RandomAccessFile(file, "rw").use { raw -> // keep page 1 (header + schema), scramble every table page
            val pageSize = 4096L
            var offset = pageSize
            while (offset < raw.length()) {
                raw.seek(offset)
                raw.write(ByteArray(pageSize.toInt()) { (it * 13 + 5).toByte() })
                offset += pageSize
            }
        }
        val damaged = file.sha256()

        val reopened = databases.reopen(name)
        val damagedStore = RoomLearningStore(reopened)
        assertEquals(ReadLearningResult.Unavailable(StoreFailure.CORRUPTED), damagedStore.read())
        assertTrue(damagedStore.commit(Scenario.start) is CommitLearningResult.Failed)
        assertTrue("an unreadable file is not \"reset\" either", damagedStore.replaceUnreadable() is CommitLearningResult.Failed)
        assertTrue(RoomPreferencesStore(reopened).observe().first() is PreferencesResult.Unavailable)
        reopened.close()
        assertTrue("the damaged file must not be deleted", file.exists())
        assertEquals("nor rewritten", damaged, file.sha256())
    }
}
