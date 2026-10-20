package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.policy.LearningReducer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The shared fake must keep the store contract Phase 3 tests will hold Room to. */
class InMemoryLearningStoreTest {
    private val command = LearningCommand.StartSession(SessionRequest.NewInCategory(FixtureCards.FOOD), listOf(CardId("g01")))
    private val started = (LearningReducer.reduce(LearningState.EMPTY, command, 1_000L, SessionId("s1")) as TransitionResult.Applied).next
    private val change = LearningChange("cmd-1", 0L, command, 1_000L, started)

    @Test fun duplicateCommandCommitsOnceAndReturnsLatest() = runBlocking {
        val store = InMemoryLearningStore()
        assertEquals(CommitLearningResult.Applied(VersionedLearning(1L, started)), store.commit(change))
        val reset = LearningChange("cmd-2", 1L, LearningCommand.ResetLearning, 2_000L, LearningState.EMPTY)
        store.commit(reset)
        assertEquals(CommitLearningResult.AlreadyApplied(VersionedLearning(2L, LearningState.EMPTY)), store.commit(change))
        assertEquals(CommitLearningResult.Failed(StoreFailure.COMMAND_ID_REUSED), store.commit(change.copy(processedAtMs = 9L)))
        assertEquals(2, store.commits)
    }

    @Test fun staleRevisionAndFailuresWriteNothing() = runBlocking {
        val store = InMemoryLearningStore()
        assertEquals(CommitLearningResult.Conflict(VersionedLearning(0L, LearningState.EMPTY)), store.commit(change.copy(expectedRevision = 5L)))
        store.failNextCommit = StoreFailure.IO
        assertEquals(CommitLearningResult.Failed(StoreFailure.IO), store.commit(change))
        val broken = started.copy(pendingAnswer = CardId("g01"))
        assertEquals(CommitLearningResult.Failed(StoreFailure.INVARIANT_VIOLATION), store.commit(change.copy(nextState = broken)))
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(0L, LearningState.EMPTY)), store.read())
        store.loseNextResponse = true
        assertEquals(CommitLearningResult.Failed(StoreFailure.IO), store.commit(change))
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(1L, started)), store.read())
    }
}
