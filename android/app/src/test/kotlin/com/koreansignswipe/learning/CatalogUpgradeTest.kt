package com.koreansignswipe.learning

import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.fixtures.*
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.ui.home.HomeViewModel
import com.koreansignswipe.ui.learning.LearningUiState
import com.koreansignswipe.ui.learning.LearningViewModel
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Upgrading the bundled curriculum must preserve history while retiring obsolete session cards. */
class CatalogUpgradeTest {
    @get:Rule val main = MainDispatcherRule()
    private val removed = CardId("g09")
    private val first = CardId("g01")
    private val second = CardId("g02")
    private val sessionId = SessionId("old-session")
    private val catalog = object : CatalogPort by FixtureCatalog() {
        override suspend fun readCards(): CatalogResult {
            val old = (FixtureCatalog().readCards() as CatalogResult.Loaded).catalog
            return CatalogResult.Loaded(old.copy(cards = old.cards.filter { it.id != removed }))
        }
    }

    private fun apply(state: LearningState, command: LearningCommand) =
        (LearningReducer.reduce(state, command, 1_000L, sessionId) as TransitionResult.Applied).next

    private fun session(ids: List<CardId>) = apply(LearningState.EMPTY,
        LearningCommand.StartSession(SessionRequest.Review(ReviewScope.All), ids))

    private inner class Harness(initial: LearningState, failCommit: Boolean = false) {
        val store = InMemoryLearningStore(VersionedLearning(5L, initial)).also {
            if (failCommit) it.failNextCommit = StoreFailure.IO
        }
        val preferences = FakePreferencesStore()
        val app = AppCoordinator(store, preferences)
        val learning = LearningCoordinator(ExecuteLearningCommand(store, catalog, FixedClock(2_000L), SequenceIds()))
        val language = FakeAppLanguagePort()
        val home by lazy { HomeViewModel(store, catalog, FixedClock(2_000L), learning, app, LocalDateProvider.UTC, language) }
        val view by lazy { LearningViewModel(store, catalog, preferences, learning, app, FixedClock(2_000L), LocalDateProvider.UTC, language) }
    }

    @Test fun removedCurrentCardIsExcludedBeforeThePhotoCanBeClassified() {
        val h = Harness(session(listOf(removed, first, second)))
        val question = h.view.uiState.value as LearningUiState.Question
        assertEquals(first, question.deck.first().cardId)
        assertEquals("the displayed photo is the command target", first, h.store.snapshot.state.session?.currentCardId)
        h.view.classify(LearningStatus.KNOWN)
        assertEquals(setOf(first), h.store.snapshot.state.records.keys)
        assertEquals(listOf(Exclusion(removed, ExclusionReason.CONTENT_REMOVED)), h.store.snapshot.state.session?.exclusions)
    }

    @Test fun deletedPendingAnswerClearsWithoutDeletingItsRecordOrHistory() {
        val pending = apply(session(listOf(removed, first)), LearningCommand.Classify(sessionId, removed, LearningStatus.REVIEW))
        val h = Harness(pending)
        assertTrue(h.view.uiState.value is LearningUiState.Question)
        val saved = h.store.snapshot.state
        assertNull(saved.pendingAnswer)
        assertEquals(pending.records, saved.records)
        assertEquals(pending.history, saved.history)
        assertEquals(pending.studyDays, saved.studyDays)
        assertEquals(first, saved.session?.currentCardId)
        assertTrue(saved.invariantViolations().isEmpty())
    }

    @Test fun allRemovedPendingSessionAllowsNewLearningFromHome() {
        val pending = apply(session(listOf(removed)), LearningCommand.Classify(sessionId, removed, LearningStatus.REVIEW))
        val h = Harness(pending)
        assertNull(h.home.uiState.value.active)
        assertNull(h.store.snapshot.state.pendingAnswer)
        h.home.start(FixtureCards.SHOPS)
        assertEquals(FixtureCards.SHOPS, (h.store.snapshot.state.session?.origin as SessionRequest.NewInCategory).categoryId)
        assertEquals(pending.records, h.store.snapshot.state.records)
    }

    @Test fun completedSummaryHasOnlyAvailableReviewWordsAndCanReviewThemAgain() {
        var completed = apply(session(listOf(removed, first)), LearningCommand.Classify(sessionId, removed, LearningStatus.REVIEW))
        completed = apply(completed, LearningCommand.AcknowledgeAnswer(sessionId, removed))
        completed = apply(completed, LearningCommand.Classify(sessionId, first, LearningStatus.REVIEW))
        completed = apply(completed, LearningCommand.AcknowledgeAnswer(sessionId, first))
        val h = Harness(completed)
        val summary = h.view.uiState.value as LearningUiState.Summary
        assertEquals(1, summary.review)
        assertEquals(listOf("커피"), summary.toReview.map { it.korean })
        h.view.reviewAgain()
        assertEquals(listOf(first), h.store.snapshot.state.session?.cardIds)
        assertEquals(completed.records, h.store.snapshot.state.records)
    }

    @Test fun validPendingAnswerStaysPendingWhenAFutureWordWasRemoved() {
        val pending = apply(session(listOf(first, removed, second)), LearningCommand.Classify(sessionId, first, LearningStatus.REVIEW))
        val h = Harness(pending)
        assertEquals(first, (h.view.uiState.value as LearningUiState.AnswerPending).card.cardId)
        assertEquals(first, h.store.snapshot.state.pendingAnswer)
        h.view.acknowledgeAnswer()
        assertEquals(second, (h.view.uiState.value as LearningUiState.Question).deck.first().cardId)
        assertEquals(pending.records, h.store.snapshot.state.records)
    }

    @Test fun failedReconciliationBlocksChoicesAndHomeRetryPreservesHistory() {
        val pending = apply(session(listOf(removed, first)), LearningCommand.Classify(sessionId, removed, LearningStatus.REVIEW))
        val h = Harness(pending, failCommit = true)
        assertTrue(h.home.uiState.value.readFailure)
        assertNull(h.home.uiState.value.active)
        assertEquals(pending, h.store.snapshot.state)
        h.home.retryRead()
        assertFalse(h.home.uiState.value.readFailure)
        assertNull(h.store.snapshot.state.pendingAnswer)
        assertEquals(pending.records, h.store.snapshot.state.records)
        assertEquals(1, h.store.commits)
    }

    @Test fun unchangedCurriculumDoesNotWriteOrExpireUndo() = runBlocking {
        val h = Harness(session(listOf(first, second)))
        h.view.uiState.value
        h.view.classify(LearningStatus.KNOWN)
        val before = h.store.snapshot
        val undo = h.learning.undoToken.value
        assertNotNull(undo)
        h.home.uiState.value
        assertEquals(before, h.store.snapshot)
        assertEquals(undo, h.learning.undoToken.value)
    }
}
