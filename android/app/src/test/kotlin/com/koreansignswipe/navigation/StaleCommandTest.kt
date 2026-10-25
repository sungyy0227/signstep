package com.koreansignswipe.navigation

import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.ui.navigation.LearningCoordinator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UND-11/12: an old command, Retry or Undo can never bring back or overwrite state saved after it. */
class StaleCommandTest {
    private val store = InMemoryLearningStore()
    private val executor = ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(1_000L), SequenceIds("a"))
    private val coordinator = LearningCoordinator(executor)
    /** Another writer on the same store (another screen's command path, or a later process). */
    private val other = ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(2_000L), SequenceIds("b"))
    private val g01 = CardId("g01")
    private val quizCard = CardId("g12")

    private suspend fun start(): SessionId =
        requireNotNull((coordinator.startSession(SessionRequest.NewInCategory(FixtureCards.FOOD)) as CommandResult.Applied).current.state.session).id

    @Test fun resetThenOldRetryNeverResurrects() = runBlocking { // UND-11
        val session = start()
        store.failNextCommit = StoreFailure.IO
        val failed = coordinator.submit(LearningCommand.Classify(session, g01, REVIEW)) as CommandResult.Failed
        assertTrue(coordinator.reset() is CommandResult.Applied)
        assertNull("Reset drops the waiting Retry", coordinator.retryFailed())
        assertTrue("the old envelope itself is refused", executor.retry(failed.envelope) is CommandResult.Conflict)
        assertEquals(LearningState.EMPTY, store.snapshot.state)
    }

    @Test fun resetThenLostResponseRetryNeverResurrects() = runBlocking { // UND-11, DB-05
        val session = start()
        store.loseNextResponse = true // the classification is saved, the screen only sees a failure
        val failed = coordinator.submit(LearningCommand.Classify(session, g01, KNOWN)) as CommandResult.Failed
        assertTrue(coordinator.reset() is CommandResult.Applied)
        val retried = executor.retry(failed.envelope)
        assertTrue(retried is CommandResult.AlreadyApplied)
        assertEquals("the receipt answers with today's state, not the old one", LearningState.EMPTY, store.snapshot.state)
        assertNull("and no Undo comes back with it", coordinator.undoToken.value)
    }

    @Test fun staleUndoCannotOverwriteNewState() = runBlocking { // UND-12
        val session = start()
        coordinator.submit(LearningCommand.Classify(session, g01, KNOWN))
        assertNotNull(coordinator.undoToken.value)
        // Saved after the token was issued, by another path: the quiz answer must survive.
        assertTrue(other.execute(LearningCommand.AnswerQuiz(quizCard, quizCard, "item-g12")) is CommandResult.Applied)
        val undo = coordinator.undoLast()
        assertEquals(RejectionReason.INVALID_UNDO, (undo as CommandResult.Rejected).reason)
        assertNull("the stale token expires", coordinator.undoToken.value)
        assertNotNull(store.snapshot.state.records[quizCard])
        assertEquals(KNOWN, store.snapshot.state.session?.results?.get(g01))
    }

    @Test fun staleCorrectionCannotOverwriteNewState() = runBlocking { // UND-12 for "I didn't know"
        val session = start()
        coordinator.submit(LearningCommand.Classify(session, g01, KNOWN))
        other.execute(LearningCommand.AnswerQuiz(quizCard, quizCard, "item-g12"))
        assertTrue(coordinator.correctToReview(g01) is CommandResult.Rejected)
        assertNotNull(store.snapshot.state.records[quizCard])
        assertEquals(KNOWN, store.snapshot.state.session?.results?.get(g01))
    }

    @Test fun ownConfirmationKeepsUndoValid() = runBlocking { // FR-10: Undo after Got it, next sign
        val session = start()
        val before = store.snapshot.state
        coordinator.submit(LearningCommand.Classify(session, g01, REVIEW))
        coordinator.submit(LearningCommand.AcknowledgeAnswer(session, g01))
        val undone = coordinator.undoLast() as CommandResult.Applied
        assertEquals(before, undone.current.state)
    }
}
