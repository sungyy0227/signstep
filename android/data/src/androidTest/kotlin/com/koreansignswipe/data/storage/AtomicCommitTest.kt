package com.koreansignswipe.data.storage

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.fixtures.FixtureCards
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AtomicCommitTest {
    private val databases = TestDatabases("atomic")
    private val s1 = SessionId("s1")
    private val g01 = CardId("g01")
    private val start = LearningCommand.StartSession(SessionRequest.NewInCategory(FixtureCards.FOOD), listOf(g01, CardId("g02")))
    private val started = (LearningReducer.reduce(LearningState.EMPTY, start, 1_000L, s1) as TransitionResult.Applied).next
    private val classify = LearningCommand.Classify(s1, g01, LearningStatus.REVIEW)
    private val classified = (LearningReducer.reduce(started, classify, 1_000L, null) as TransitionResult.Applied).next
    private val startChange = LearningChange("start", 0L, start, 1_000L, started)
    private val classifyChange = LearningChange("classify", 1L, classify, 1_000L, classified)

    /** Fails inside the commit transaction at a chosen SQL step. */
    private class FaultyDao(private val real: LearningDao) : LearningDao by real {
        var failBeforeStateWrite = false
        var failAfterStateWrite = false

        override suspend fun writeState(state: LearningStateEntity) {
            if (failBeforeStateWrite) throw SQLiteException("injected: before state write")
            real.writeState(state)
        }

        override suspend fun insertReceipt(receipt: CommandReceiptEntity) {
            if (failAfterStateWrite) throw SQLiteException("injected: state written, receipt failed")
            real.insertReceipt(receipt)
        }
    }

    @After fun tearDown() = databases.closeAll()

    @Test fun writeFailureRollsBackEveryField() = runBlocking { // DB-01, DB-02
        val (_, db) = databases.fresh()
        val dao = FaultyDao(db.learningDao())
        val store = RoomLearningStore(db, dao)
        assertEquals(CommitLearningResult.Applied(VersionedLearning(1L, started)), store.commit(startChange))

        dao.failAfterStateWrite = true
        assertEquals(CommitLearningResult.Failed(StoreFailure.IO), store.commit(classifyChange))
        // record, session result, cursor and pending answer are all still the pre-command values
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(1L, started)), store.read())
        assertEquals(1, db.learningDao().receiptCount())

        dao.failAfterStateWrite = false
        dao.failBeforeStateWrite = true
        assertEquals(CommitLearningResult.Failed(StoreFailure.IO), store.commit(classifyChange))
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(1L, started)), store.read())

        // Nothing of the failed attempts survived: the same change now applies exactly once.
        dao.failBeforeStateWrite = false
        assertEquals(CommitLearningResult.Applied(VersionedLearning(2L, classified)), store.commit(classifyChange))
        assertEquals(2, db.learningDao().receiptCount())
    }

    @Test fun committedStateSurvivesReopen() = runBlocking {
        val (name, db) = databases.fresh()
        RoomLearningStore(db).commit(startChange)
        RoomLearningStore(db).commit(classifyChange)
        db.close()
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(2L, classified)), RoomLearningStore(databases.reopen(name)).read())
    }

    @Test fun corruptOpenDoesNotDeleteFile() = runBlocking { // DB-12 file protection
        val (name, db) = databases.fresh()
        RoomLearningStore(db).commit(startChange)
        db.close()
        val file = databases.file(name)
        listOf("-wal", "-shm", "-journal").forEach { java.io.File(file.path + it).delete() }
        file.writeBytes(ByteArray(file.length().toInt()) { (it * 31 + 7).toByte() }) // not an SQLite file any more
        val damaged = file.sha256()

        val reopened = databases.reopen(name)
        val store = RoomLearningStore(reopened)
        assertEquals(ReadLearningResult.Unavailable(StoreFailure.CORRUPTED), store.read())
        assertEquals(CommitLearningResult.Failed(StoreFailure.CORRUPTED), store.commit(startChange))
        assertEquals(ReadLearningResult.Unavailable(StoreFailure.CORRUPTED), store.read())
        reopened.close()
        assertTrue("the damaged file must not be deleted", file.exists())
        assertEquals("nor replaced by an empty database", damaged, file.sha256())
    }

    @Test fun explicitResetReplacesOnlyUndecodableLearning() = runBlocking { // ER-05, DB-12
        val (name, db) = databases.fresh()
        val store = RoomLearningStore(db)
        store.commit(startChange)
        val readable = (store.read() as ReadLearningResult.Loaded).learning
        assertEquals("readable learning is never replaced this way", CommitLearningResult.Conflict(readable), store.replaceUnreadable())

        db.learningDao().writeState(LearningStateEntity(revision = 9L, schemaVersion = 2, payloadJson = "{ damaged"))
        assertEquals(ReadLearningResult.Unavailable(StoreFailure.CORRUPTED), store.read())
        assertEquals(CommitLearningResult.Applied(VersionedLearning(10L, LearningState.EMPTY)), store.replaceUnreadable())
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(10L, LearningState.EMPTY)), RoomLearningStore(databases.reopen(name)).read())
        assertTrue(db.learningDao().history().isEmpty())
    }

    @Test fun newerSchemaFileIsReportedAndKept() = runBlocking { // no destructive migration
        val (name, db) = databases.fresh()
        RoomLearningStore(db).commit(startChange)
        // One version past whatever this build writes, so the test keeps meaning "newer" after each upgrade.
        val newer = db.openHelper.readableDatabase.version + 1
        db.close()
        val path = databases.file(name).path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version = newer }

        val reopened = databases.reopen(name)
        assertEquals(ReadLearningResult.Unavailable(StoreFailure.UNSUPPORTED_SCHEMA), RoomLearningStore(reopened).read())
        reopened.close()
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY).use { raw ->
            assertEquals(newer, raw.version)
            raw.rawQuery("SELECT revision FROM learning_state WHERE singletonId = 1", null).use { cursor ->
                assertTrue("the learning row must still be there", cursor.moveToFirst())
                assertEquals(1L, cursor.getLong(0))
            }
        }
    }
}
