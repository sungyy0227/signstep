package com.koreansignswipe.learning

import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.ui.learning.Answer
import com.koreansignswipe.ui.learning.LearningFailure
import com.koreansignswipe.ui.learning.LearningUiState
import com.koreansignswipe.ui.learning.LearningViewModel
import com.koreansignswipe.ui.learning.ReviewItem
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import com.koreansignswipe.ui.navigation.Route
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LearningViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    /** Holds commits until the test opens the gate, so the "saving" state can be observed. */
    private class GatedStore(val inner: InMemoryLearningStore = InMemoryLearningStore()) : LearningStore by inner {
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun commit(change: LearningChange): CommitLearningResult {
            gate?.await()
            return inner.commit(change)
        }
    }

    private val store = GatedStore()
    private val app = AppCoordinator(store, FakePreferencesStore())
    private val learning = LearningCoordinator(ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(1_000L), SequenceIds()))
    // Created on first use, after MainDispatcherRule has installed the test Main dispatcher.
    private val viewModel by lazy { LearningViewModel(store, FixtureCatalog(), FakePreferencesStore(), learning, app) }

    private fun start(category: CategoryId) = runBlocking { learning.startSession(SessionRequest.NewInCategory(category)) }
    private val state get() = viewModel.uiState.value
    private fun question() = state as? LearningUiState.Question ?: error("expected Question, got $state")
    private fun answer() = state as? LearningUiState.AnswerPending ?: error("expected AnswerPending, got $state")

    @Test fun leftRevealsOnlyAfterSave() { // QUIZ-03
        start(FixtureCards.FOOD)
        assertEquals(0, question().header.done)
        store.gate = CompletableDeferred()
        viewModel.classify(REVIEW)
        val saving = question()
        assertTrue("buttons lock while the choice is saved", saving.saving)
        assertEquals("nothing is revealed before the commit", CardId("g01"), saving.deck.first().cardId)
        store.gate!!.complete(Unit)
        val revealed = answer()
        assertEquals(Answer("커피", "Meaning of 커피", "Context of 커피"), revealed.answer)
        assertEquals(CardId("g01"), revealed.card.cardId)
        assertEquals("the answer keeps the classified photo's number", 1, revealed.header.index)
        assertEquals(1, revealed.header.done)
        assertFalse(revealed.isLast)
        assertEquals(CardId("g01"), store.inner.snapshot.state.pendingAnswer)
    }

    @Test fun rightNeverRevealsMeaning() { // QUIZ-01, QUIZ-02
        start(FixtureCards.FOOD)
        assertFalse("the question carries no meaning or context", question().toString().contains("Meaning of"))
        viewModel.classify(KNOWN)
        val next = question()
        assertEquals(CardId("g02"), next.deck.first().cardId)
        assertEquals(2, next.header.index)
        assertEquals(1, next.header.done)
        assertNull(store.inner.snapshot.state.pendingAnswer)
        assertFalse(next.toString().contains("Meaning of"))
    }

    @Test fun pendingAnswerBlocksClassifyUntilConfirmed() { // QUIZ-04, QUIZ-05
        start(FixtureCards.FOOD)
        viewModel.classify(REVIEW)
        val commits = store.inner.commits
        viewModel.classify(KNOWN)
        assertEquals("no second choice while the answer is open", commits, store.inner.commits)
        val records = store.inner.snapshot.state.records
        viewModel.acknowledgeAnswer()
        assertEquals(CardId("g02"), question().deck.first().cardId)
        assertEquals("confirming changes no dates", records, store.inner.snapshot.state.records)
    }

    @Test fun lastLeftWaitsBeforeSummary() { // QUIZ-06
        start(FixtureCards.PLACES)
        viewModel.classify(KNOWN)
        viewModel.classify(KNOWN)
        viewModel.classify(REVIEW)
        val last = answer()
        assertTrue(last.isLast)
        assertEquals("공방", last.answer.korean)
        viewModel.acknowledgeAnswer()
        val summary = state as? LearningUiState.Summary ?: error("expected Summary, got $state")
        assertEquals(Triple(3, 2, 1), Triple(summary.viewed, summary.known, summary.review))
        assertEquals(0, summary.skipped)
        assertEquals(listOf(ReviewItem("공방", "Meaning of 공방")), summary.toReview)
    }

    @Test fun deckUsesNextRealCards() { // QUIZ-07
        start(FixtureCards.PLACES)
        assertEquals(listOf("g15", "g18", "g20"), question().deck.map { it.cardId.value })
        viewModel.classify(KNOWN)
        assertEquals(listOf("g18", "g20"), question().deck.map { it.cardId.value })
        viewModel.classify(KNOWN)
        assertEquals("the last card has no fake back card", listOf("g20"), question().deck.map { it.cardId.value })
    }

    @Test fun classifyFailureKeepsTheAnswerHidden() { // ER-01
        start(FixtureCards.FOOD)
        store.inner.failNextCommit = StoreFailure.IO
        viewModel.classify(REVIEW)
        val failed = question()
        assertEquals(LearningFailure.CLASSIFY, failed.failure)
        assertTrue(store.inner.snapshot.state.records.isEmpty())
        viewModel.retry()
        assertEquals("Retry commits the same choice", CardId("g01"), answer().card.cardId)
        assertEquals(1, store.inner.snapshot.state.records.size)
    }

    @Test fun acknowledgeFailureKeepsTheAnswerOpen() { // ER-02
        start(FixtureCards.FOOD)
        viewModel.classify(REVIEW)
        store.inner.failNextCommit = StoreFailure.IO
        viewModel.acknowledgeAnswer()
        assertEquals(LearningFailure.ACKNOWLEDGE, answer().failure)
        viewModel.cancelFailure()
        assertNull(answer().failure)
        assertEquals("Cancel never confirms the answer", CardId("g01"), store.inner.snapshot.state.pendingAnswer)
    }

    @Test fun doubleTapSavesOneChoice() { // DB-04 at the screen
        start(FixtureCards.FOOD)
        store.gate = CompletableDeferred()
        viewModel.classify(KNOWN)
        viewModel.classify(KNOWN)
        store.gate!!.complete(Unit)
        assertEquals(1, store.inner.snapshot.state.session?.cursor)
    }

    @Test fun heldRightSwipeShowsTheMeaningWithoutSaving() { // FR-26, QUIZ-13
        start(FixtureCards.FOOD)
        val commits = store.inner.commits
        viewModel.peek(true)
        assertEquals(Answer("커피", "Meaning of 커피", "Context of 커피"), question().peek)
        assertEquals("the preview saves nothing", commits, store.inner.commits)
        viewModel.peek(false)
        assertNull(question().peek)
        viewModel.peek(true)
        viewModel.classify(KNOWN)
        assertNull("a choice closes the preview", question().peek)
        assertEquals(CardId("g02"), question().deck.first().cardId)
    }

    @Test fun previewNeverOpensWhileSavingOrFailed() { // FR-26 6.3
        start(FixtureCards.FOOD)
        store.gate = CompletableDeferred()
        viewModel.classify(KNOWN)
        viewModel.peek(true)
        assertNull(question().peek)
        store.gate!!.complete(Unit)
        store.inner.failNextCommit = StoreFailure.IO
        viewModel.classify(KNOWN)
        viewModel.peek(true)
        assertNull(question().peek)
    }

    @Test fun newWordChipOnlyForNeverClassifiedCards() {
        start(FixtureCards.FOOD)
        assertTrue(question().deck.first().isNew)
        viewModel.classify(REVIEW)
        viewModel.acknowledgeAnswer()
        viewModel.close()
        runBlocking { learning.startSession(SessionRequest.Browse(FixtureCards.FOOD, 0), replaceActive = true) }
        assertFalse("g01 now has a record", question().deck.first().isNew)
    }

    @Test fun summaryHomeEndsTheUndoWindow() {
        start(FixtureCards.PLACES)
        repeat(3) { viewModel.classify(KNOWN) }
        assertTrue(state is LearningUiState.Summary)
        assertTrue(learning.undoToken.value != null)
        viewModel.finishSummary()
        assertNull(learning.undoToken.value)
        assertEquals(Route.Home, app.route.value)
    }
}
