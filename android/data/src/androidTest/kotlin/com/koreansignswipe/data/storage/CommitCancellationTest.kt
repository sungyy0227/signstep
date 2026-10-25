package com.koreansignswipe.data.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** DB-15: a command cancelled before or inside its transaction changes nothing; one cancelled after it reads the saved result. */
@RunWith(AndroidJUnit4::class)
class CommitCancellationTest {
    private val databases = TestDatabases("cancel")
    private var hold: Hold? = null

    @After fun tearDown() = databases.closeAll()

    private suspend fun started(): Pair<SignSwipeDatabase, RoomLearningStore> {
        val (_, db) = databases.fresh()
        val store = RoomLearningStore(db, HoldingDao(db.learningDao()) { hold })
        assertEquals(CommitLearningResult.Applied(VersionedLearning(1L, Scenario.started)), store.commit(Scenario.start))
        return db to store
    }

    private val classify = Scenario.classify("classify", 1L, Scenario.started, Scenario.g01, LearningStatus.REVIEW)

    private suspend fun cancelAt(point: FaultPoint, store: LearningStore) = coroutineScope {
        hold = Hold(point)
        val job = launch(Dispatchers.IO) { store.commit(classify) }
        withTimeout(10_000) { hold!!.reached.await() }
        job.cancel()
        hold!!.release()
        job.join()
        hold = null
    }

    @Test fun cancelBeforeWriteChangesNothing() = runBlocking {
        val (db, store) = started()
        cancelAt(FaultPoint.BEFORE_WRITE, store)
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(1L, Scenario.started)), store.read())
        assertEquals(1, db.learningDao().receiptCount())
        assertEquals("the same command then applies once", CommitLearningResult.Applied(VersionedLearning(2L, classify.nextState)), store.commit(classify))
    }

    @Test fun cancelAfterStateWriteRollsBack() = runBlocking {
        val (db, store) = started()
        cancelAt(FaultPoint.AFTER_STATE_WRITE, store)
        assertEquals("the half-written state is rolled back", ReadLearningResult.Loaded(VersionedLearning(1L, Scenario.started)), store.read())
        assertEquals(1, db.learningDao().receiptCount())
        assertEquals(0, db.learningDao().history().size)
    }

    @Test fun cancelAfterCommitReadsPersistedResult() = runBlocking {
        val (db, store) = started()
        cancelAt(FaultPoint.AFTER_COMMIT_BEFORE_RESPONSE, HoldingStore(store) { hold })
        val saved = VersionedLearning(2L, classify.nextState)
        assertEquals("the caller never heard back, but the DB has it", ReadLearningResult.Loaded(saved), store.read())
        assertEquals("Retry finds the receipt instead of applying twice", CommitLearningResult.AlreadyApplied(saved), store.commit(classify))
        assertEquals(1, db.learningDao().history().size)
        assertEquals(2, db.learningDao().receiptCount())
    }
}
