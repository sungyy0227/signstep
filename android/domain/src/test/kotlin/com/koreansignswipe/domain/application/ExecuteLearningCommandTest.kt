package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExecuteLearningCommandTest {
    private val store = InMemoryLearningStore()
    private val catalog = FixtureCatalog()
    private val clock = FixedClock(1_000L)
    private val executor = ExecuteLearningCommand(store, catalog, clock, SequenceIds("id"))
    private val g01 = CardId("g01")
    private val g02 = CardId("g02")
    private val food = SessionRequest.NewInCategory(FixtureCards.FOOD)

    private fun CommandResult.applied() = this as? CommandResult.Applied ?: error("expected Applied, got $this")

    private suspend fun startFood(): SessionId = requireNotNull(executor.startSession(food).applied().current.state.session).id

    @Test fun startSessionFreezesSelectionTimeAndIds() = runBlocking {
        val result = executor.startSession(food).applied()
        val session = requireNotNull(result.current.state.session)
        assertEquals(FixtureCards.byCategory(FixtureCards.FOOD).map { it.id }, session.cardIds)
        assertEquals(SessionId("id-2"), session.id)
        assertEquals("id-1", result.envelope.commandId)
        assertEquals(SessionId("id-2"), result.envelope.newSessionId)
        assertEquals(0L, result.envelope.expectedRevision)
        assertEquals(1_000L, result.envelope.processedAtMs)
        assertEquals(VersionedLearning(1L, result.current.state), store.snapshot)
    }

    @Test fun explicitResetReplacesOnlyUnreadableLearning() = runBlocking { // ER-05, DB-11/12, UND-10
        startFood()
        val readable = executor.reset().applied()
        assertEquals("readable learning goes through the normal command", LearningCommand.ResetLearning, readable.envelope.change.command)
        assertEquals(VersionedLearning(2L, LearningState.EMPTY), store.snapshot)

        startFood()
        store.damaged = StoreFailure.CORRUPTED
        assertEquals("nothing else may overwrite damage", CommandResult.Unavailable(StoreFailure.CORRUPTED), executor.startSession(food))
        val replaced = executor.reset().applied()
        assertEquals(VersionedLearning(4L, LearningState.EMPTY), replaced.current)
        assertEquals(UndoEffect.Expire, replaced.envelope.undoEffect)
        assertEquals(VersionedLearning(4L, LearningState.EMPTY), store.snapshot)
        assertNull(store.damaged)
    }

    @Test fun failedUnreadableResetKeepsTheDamage() = runBlocking { // ER-09
        store.damaged = StoreFailure.UNSUPPORTED_SCHEMA
        store.failNextCommit = StoreFailure.IO
        assertEquals(CommandResult.Unavailable(StoreFailure.IO), executor.reset())
        assertEquals(StoreFailure.UNSUPPORTED_SCHEMA, store.damaged)
    }

    @Test fun classifyCommitsRecordResultCursorAndPendingTogether() = runBlocking { // QUIZ-03 through the store
        val session = startFood()
        val result = executor.execute(LearningCommand.Classify(session, g01, REVIEW)).applied()
        val state = store.snapshot.state
        assertEquals(LearningRecord(g01, 1, 86_401_000L, 1_000L, 0, 1, true), state.records[g01])
        assertEquals(1, state.session?.cursor)
        assertEquals(g01, state.pendingAnswer)
        assertEquals(2L, store.snapshot.revision)
        assertTrue(result.envelope.undoEffect is UndoEffect.Issue)
    }

    @Test fun commitFailureKeepsEveryFieldAndRetryUsesTheFrozenEnvelope() = runBlocking { // DB-01, DB-03
        val session = startFood()
        val before = store.snapshot
        store.failNextCommit = StoreFailure.IO
        val failed = executor.execute(LearningCommand.Classify(session, g01, REVIEW)) as CommandResult.Failed
        assertEquals(before, store.snapshot)
        clock.advanceBy(60_000L) // a later Retry must not re-sample the time or the id
        val retried = executor.retry(failed.envelope).applied()
        assertEquals(failed.envelope, retried.envelope)
        assertEquals(86_401_000L, store.snapshot.state.records[g01]?.nextReviewAtMs)
        assertEquals(2, store.commits)
    }

    @Test fun lostResponseRetryReturnsLatestState() = runBlocking { // DB-05
        val session = startFood()
        store.loseNextResponse = true
        val lost = executor.execute(LearningCommand.Classify(session, g01, KNOWN)) as CommandResult.Failed
        val retried = executor.retry(lost.envelope) as CommandResult.AlreadyApplied
        assertEquals(store.snapshot, retried.current)
        assertEquals(1, store.snapshot.state.records.size)
        assertEquals(2, store.commits)
    }

    @Test fun doubleTapClassifiesOnce() = runBlocking { // DB-04 at the use-case level
        val session = startFood()
        val results = (1..2).map { async(Dispatchers.Default) { executor.execute(LearningCommand.Classify(session, g01, KNOWN)) } }.awaitAll()
        assertEquals(1, results.count { it is CommandResult.Applied })
        assertEquals(RejectionReason.NOT_CURRENT_CARD, results.filterIsInstance<CommandResult.Rejected>().single().reason)
        assertEquals(1, store.snapshot.state.session?.cursor)
        assertEquals(2, store.commits)
    }

    @Test fun staleRetryIsAConflictAndNeverReapplied() = runBlocking {
        val session = startFood()
        store.failNextCommit = StoreFailure.IO
        val failed = executor.execute(LearningCommand.Classify(session, g01, REVIEW)) as CommandResult.Failed
        executor.execute(LearningCommand.Classify(session, g01, KNOWN)).applied()
        val latest = store.snapshot
        assertEquals(CommandResult.Conflict(latest), executor.retry(failed.envelope))
        assertEquals(KNOWN, store.snapshot.state.records[g01]?.status)
    }

    @Test fun rejectedOrUnreadableCommandsWriteNothing() = runBlocking {
        val session = startFood()
        val before = store.snapshot
        assertEquals(CommandResult.Rejected(RejectionReason.NOT_CURRENT_CARD, before),
            executor.execute(LearningCommand.Classify(session, g02, KNOWN)))
        store.failNextRead = StoreFailure.CORRUPTED
        assertEquals(CommandResult.Unavailable(StoreFailure.CORRUPTED), executor.execute(LearningCommand.Classify(session, g01, KNOWN)))
        assertEquals(before, store.snapshot)
        assertEquals(1, store.commits)
    }

    @Test fun emptyOrUnreadableCatalogNeverStartsASession() = runBlocking {
        val allKnown = FixtureCards.byCategory(FixtureCards.PLACES).associate { it.id to LearningRecord(it.id, 3, 604_800_000L, 0L, 1, 0, false) }
        val known = ExecuteLearningCommand(InMemoryLearningStore(VersionedLearning(5L, LearningState(records = allKnown))),
            catalog, clock, SequenceIds())
        val rejected = known.startSession(SessionRequest.NewInCategory(FixtureCards.PLACES)) as CommandResult.Rejected
        assertEquals(RejectionReason.NO_AVAILABLE_CARDS, rejected.reason)
        catalog.failure = CatalogFailure.MALFORMED
        assertEquals(CommandResult.CatalogUnavailable(CatalogFailure.MALFORMED), executor.startSession(food))
        assertNull(store.snapshot.state.session)
    }
}
