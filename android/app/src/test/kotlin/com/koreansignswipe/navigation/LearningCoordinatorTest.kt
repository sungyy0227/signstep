package com.koreansignswipe.navigation

import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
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

/** The process-memory owner of the Undo token and the failed envelope (design 5.2/5.3). */
class LearningCoordinatorTest {
    private val store = InMemoryLearningStore()
    private val coordinator = LearningCoordinator(ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(1_000L), SequenceIds()))
    private val g01 = CardId("g01")
    private val g02 = CardId("g02")

    private suspend fun start(): SessionId {
        val result = coordinator.startSession(SessionRequest.NewInCategory(FixtureCards.FOOD)) as CommandResult.Applied
        return requireNotNull(result.current.state.session).id
    }

    @Test fun classificationIssuesTokenAndConfirmationKeepsIt() = runBlocking {
        val session = start()
        val before = store.snapshot.state
        coordinator.submit(LearningCommand.Classify(session, g01, REVIEW))
        val token = requireNotNull(coordinator.undoToken.value)
        assertEquals(before, token.previous)
        assertEquals(g01, token.classifiedCardId)
        coordinator.submit(LearningCommand.AcknowledgeAnswer(session, g01))
        val kept = requireNotNull(coordinator.undoToken.value)
        assertEquals("the same choice stays undoable", token.copy(savedRevision = kept.savedRevision), kept)
        assertEquals("and follows the confirmation's saved revision", store.snapshot.revision, kept.savedRevision)
    }

    @Test fun undoRestoresOnceAndKeepsRevisionGrowing() = runBlocking {
        val session = start()
        val before = store.snapshot
        coordinator.submit(LearningCommand.Classify(session, g01, KNOWN))
        val undone = coordinator.undoLast() as CommandResult.Applied
        assertEquals(before.state, undone.current.state)
        assertEquals(before.revision + 2, undone.current.revision)
        assertNull(coordinator.undoToken.value)
        assertNull("no second Undo without a new classification", coordinator.undoLast())
    }

    @Test fun newSessionSkipAndLeavingSummaryExpireTheToken() = runBlocking {
        val session = start()
        coordinator.submit(LearningCommand.Classify(session, g01, KNOWN))
        coordinator.submit(LearningCommand.SkipImage(session, g02))
        assertNull(coordinator.undoToken.value)
        coordinator.submit(LearningCommand.Classify(session, CardId("g03"), KNOWN))
        coordinator.startSession(SessionRequest.NewInCategory(FixtureCards.SHOPS), replaceActive = true)
        assertNull(coordinator.undoToken.value)
        val shops = requireNotNull(store.snapshot.state.session).id
        coordinator.submit(LearningCommand.Classify(shops, CardId("g11"), KNOWN))
        coordinator.expireUndo()
        assertNull(coordinator.undoToken.value)
    }

    @Test fun failedCommandIsRetriedAsTheSameEnvelopeOrCancelled() = runBlocking { // ER-01 storage side
        val session = start()
        store.failNextCommit = StoreFailure.IO
        val failed = coordinator.submit(LearningCommand.Classify(session, g01, REVIEW)) as CommandResult.Failed
        assertEquals(failed.envelope, coordinator.failedEnvelope.value)
        assertNull("a failed classification does not issue a token", coordinator.undoToken.value)
        val retried = coordinator.retryFailed() as CommandResult.Applied
        assertEquals(failed.envelope, retried.envelope)
        assertNull(coordinator.failedEnvelope.value)
        assertNotNull(coordinator.undoToken.value)

        store.failNextCommit = StoreFailure.IO
        coordinator.submit(LearningCommand.AcknowledgeAnswer(session, g01))
        coordinator.cancelFailure()
        assertNull(coordinator.failedEnvelope.value)
        assertNull(coordinator.retryFailed())
        assertEquals("cancel never confirms the answer", g01, store.snapshot.state.pendingAnswer)
    }

    @Test fun conflictOrStaleUndoExpiresTheToken() = runBlocking { // UND-12 at the coordinator
        val session = start()
        coordinator.submit(LearningCommand.Classify(session, g01, KNOWN))
        // Another writer reset the data behind this process' back.
        store.commit(LearningChange("external", store.snapshot.revision,
            LearningCommand.ResetLearning, 2_000L, LearningState.EMPTY))
        val stale = coordinator.undoLast()
        assertTrue("$stale", stale is CommandResult.Rejected)
        assertNull(coordinator.undoToken.value)
        assertEquals(LearningState.EMPTY, store.snapshot.state)
    }
}
