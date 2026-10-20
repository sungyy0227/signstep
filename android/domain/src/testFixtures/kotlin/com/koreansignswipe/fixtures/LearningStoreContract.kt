package com.koreansignswipe.fixtures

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
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.domain.port.LearningStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * QLT-03: one LearningStore contract with one set of expected results, run against the in-memory
 * fake on the JVM and against the Room adapter on a device (DB-04..10).
 */
abstract class LearningStoreContract {
    /** A new, empty store. Called once per test. */
    protected abstract fun newStore(): LearningStore

    protected open fun closeStores() = Unit

    @After fun tearDownStores() = closeStores()

    private val s1 = SessionId("s1")
    private val g01 = CardId("g01")
    private val g02 = CardId("g02")
    private val start = LearningCommand.StartSession(SessionRequest.NewInCategory(FixtureCards.FOOD), listOf(g01, g02))
    private val started = applied(LearningState.EMPTY, start, 1_000L, s1).next

    private fun applied(state: LearningState, command: LearningCommand, at: Long, id: SessionId? = null) =
        LearningReducer.reduce(state, command, at, id) as TransitionResult.Applied

    private fun startChange(commandId: String = "start", revision: Long = 0L) =
        LearningChange(commandId, revision, start, 1_000L, started)

    private fun resetChange(commandId: String, revision: Long) =
        LearningChange(commandId, revision, LearningCommand.ResetLearning, 2_000L + revision, LearningState.EMPTY)

    private suspend fun LearningStore.loaded(): VersionedLearning =
        (read() as? ReadLearningResult.Loaded)?.learning ?: error("store must be readable: ${read()}")

    @Test fun firstInstallReadsEmptyAtRevisionZero() = runBlocking {
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(0L, LearningState.EMPTY)), newStore().read())
    }

    @Test fun commitPersistsAndPublishesOnlyTheCommittedState() = runBlocking {
        val store = newStore()
        assertEquals(CommitLearningResult.Applied(VersionedLearning(1L, started)), store.commit(startChange()))
        assertEquals(VersionedLearning(1L, started), store.loaded())
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(1L, started)), store.observe().first())
    }

    @Test fun duplicateCommandCommitsOnce() = runBlocking { // DB-04
        val store = newStore()
        val results = (1..8).map { async(Dispatchers.Default) { store.commit(startChange()) } }.awaitAll()
        assertEquals(1, results.count { it is CommitLearningResult.Applied })
        assertEquals(7, results.count { it == CommitLearningResult.AlreadyApplied(VersionedLearning(1L, started)) })
        assertEquals(VersionedLearning(1L, started), store.loaded())
    }

    @Test fun lostResponseRetryReturnsLatestState() = runBlocking { // DB-05, DB-08
        val store = newStore()
        store.commit(startChange()) // the caller never sees this response
        val classified = applied(started, LearningCommand.Classify(s1, g01, LearningStatus.KNOWN), 1_500L).next
        store.commit(LearningChange("classify", 1L, LearningCommand.Classify(s1, g01, LearningStatus.KNOWN), 1_500L, classified))
        // The retry gets the newest state, never the snapshot of its own (older) commit.
        assertEquals(CommitLearningResult.AlreadyApplied(VersionedLearning(2L, classified)), store.commit(startChange()))
        assertEquals(VersionedLearning(2L, classified), store.loaded())
    }

    @Test fun sameIdDifferentDigestRejected() = runBlocking { // DB-06
        val store = newStore()
        store.commit(startChange())
        val sameIdOtherTime = startChange().copy(processedAtMs = 1_001L)
        assertEquals(CommitLearningResult.Failed(StoreFailure.COMMAND_ID_REUSED), store.commit(sameIdOtherTime))
        assertEquals(CommitLearningResult.Failed(StoreFailure.COMMAND_ID_REUSED),
            store.commit(startChange().copy(nextState = LearningState.EMPTY)))
        assertEquals(VersionedLearning(1L, started), store.loaded())
    }

    @Test fun sameExpectedRevisionAppliesOnlyOne() = runBlocking { // DB-07
        val store = newStore()
        val results = listOf(startChange("a"), resetChange("b", 0L))
            .map { change -> async(Dispatchers.Default) { store.commit(change) } }.awaitAll()
        val winner = results.filterIsInstance<CommitLearningResult.Applied>().single().current
        assertEquals(CommitLearningResult.Conflict(winner), results.single { it !is CommitLearningResult.Applied })
        assertEquals(winner, store.loaded())
        assertEquals(1L, winner.revision)
    }

    @Test fun prunedReceiptRetryIsBlockedByRevision() = runBlocking { // DB-09
        val store = newStore()
        val changes = (0 until 201).map { resetChange("reset-$it", it.toLong()) }
        changes.forEach { assertTrue(store.commit(it) is CommitLearningResult.Applied) }
        val latest = VersionedLearning(201L, LearningState.EMPTY)
        // 200 receipts survive (reset-1..reset-200); reset-0's receipt is gone but its revision is stale.
        assertEquals(CommitLearningResult.Conflict(latest), store.commit(changes[0]))
        assertEquals(CommitLearningResult.AlreadyApplied(latest), store.commit(changes[1]))
        assertEquals(CommitLearningResult.AlreadyApplied(latest), store.commit(changes[200]))
        assertEquals(latest, store.loaded())
    }

    @Test fun undoAndResetKeepIncreasingRevision() = runBlocking { // DB-10
        val store = newStore()
        store.commit(startChange())
        val classify = LearningCommand.Classify(s1, g01, LearningStatus.REVIEW)
        val classified = applied(started, classify, 1_500L)
        store.commit(LearningChange("classify", 1L, classify, 1_500L, classified.next))
        val undo = LearningCommand.Undo((classified.undo as UndoEffect.Issue).token("classify"))
        assertEquals(CommitLearningResult.Applied(VersionedLearning(3L, started)),
            store.commit(LearningChange("undo", 2L, undo, 1_600L, started)))
        assertEquals(CommitLearningResult.Applied(VersionedLearning(4L, LearningState.EMPTY)), store.commit(resetChange("reset", 3L)))
    }

    @Test fun contradictoryStateIsNeverWritten() = runBlocking {
        val store = newStore()
        val broken = startChange().copy(nextState = started.copy(pendingAnswer = g02))
        assertEquals(CommitLearningResult.Failed(StoreFailure.INVARIANT_VIOLATION), store.commit(broken))
        assertEquals(VersionedLearning(0L, LearningState.EMPTY), store.loaded())
        assertEquals(CommitLearningResult.Applied(VersionedLearning(1L, started)), store.commit(startChange()))
    }
}
