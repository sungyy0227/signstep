package com.koreansignswipe.learning

import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.policy.SelectionPolicy
import com.koreansignswipe.domain.port.LocalDateProvider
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
import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.locale.LanguageAwareCatalog
import com.koreansignswipe.platform.locale.LanguageChoice
import com.koreansignswipe.ui.learning.Answer
import com.koreansignswipe.ui.learning.KnownCheck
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
    private val languages = FakeAppLanguagePort(device = listOf("en-US"))
    private val catalog = LanguageAwareCatalog()
    private val viewModel by lazy { LearningViewModel(store, catalog, FakePreferencesStore(), learning, app, FixedClock(1_000L), LocalDateProvider.UTC, languages) }

    private fun start(category: CategoryId) = runBlocking { learning.startSession(SessionRequest.NewInCategory(category)) }
    private val state get() = viewModel.uiState.value
    private fun question() = state as? LearningUiState.Question ?: error("expected Question, got $state")
    private fun answer() = state as? LearningUiState.AnswerPending ?: error("expected AnswerPending, got $state")

    @Test fun bothPacksMissingKeepsPendingAndShowsError() {
        catalog.unavailable = true
        start(FixtureCards.FOOD)
        question()
        viewModel.classify(REVIEW)
        assertNull(answer().answer.meaning)
        assertNull(answer().answer.context)
        assertTrue(answer().canUndo)
        val saved = store.inner.snapshot
        viewModel.acknowledgeAnswer()
        assertEquals("missing explanation must never be acknowledged", saved, store.inner.snapshot)
        catalog.unavailable = false
        viewModel.retry()
        assertEquals("Meaning of 커피", answer().answer.meaning)
        assertEquals(saved, store.inner.snapshot)
        viewModel.acknowledgeAnswer()
        assertNull(store.inner.snapshot.state.pendingAnswer)
    }

    @Test fun fallbackAnswerRetainsNoticeWithoutMixingLanguages() {
        catalog.fallback = true
        languages.choose(LanguageChoice.Explicit("ja"))
        start(FixtureCards.FOOD)
        question()
        viewModel.classify(REVIEW)
        assertEquals("Meaning of 커피", answer().answer.meaning)
        assertTrue(answer().answer.isFallback)
    }

    @Test fun languageChangeKeepsTheAnswerAndRereadsItsMeaning() { // LOC-07, FR-24
        start(FixtureCards.FOOD)
        question()
        viewModel.classify(REVIEW)
        assertEquals("Meaning of 커피", answer().answer.meaning)
        val saved = store.inner.snapshot
        languages.choose(LanguageChoice.Explicit("ja"))
        assertEquals("the same card stays open", CardId("g01"), answer().card.cardId)
        assertEquals("意味 Meaning of 커피", answer().answer.meaning)
        assertEquals("a language change writes nothing", saved, store.inner.snapshot)
    }

    @Test fun undoDoesNotResetLocaleOrVoice() { // UND-08
        start(FixtureCards.FOOD)
        languages.choose(LanguageChoice.Explicit("ja"))
        question()
        viewModel.classify(KNOWN)
        viewModel.undo()
        assertEquals("the photo is back", CardId("g01"), question().deck.first().cardId)
        assertEquals("Undo leaves the app language alone", LanguageChoice.Explicit("ja"), languages.current().choice)
        assertEquals("and never chose a language itself", listOf<LanguageChoice>(LanguageChoice.Explicit("ja")), languages.choices)
    }

    @Test fun slowJapaneseResponseCannotReplaceEnglish() { // LOC-07 response order
        start(FixtureCards.FOOD)
        question()
        viewModel.classify(REVIEW)
        catalog.japaneseGate = CompletableDeferred()
        languages.choose(LanguageChoice.Explicit("ja"))
        languages.choose(LanguageChoice.System)
        catalog.japaneseGate!!.complete(Unit)
        assertEquals("the late Japanese read is dropped", "Meaning of 커피", answer().answer.meaning)
    }

    @Test fun languageChangeWhileSavingKeepsOneWrite() { // LOC-07 during a commit
        start(FixtureCards.FOOD)
        question()
        store.gate = CompletableDeferred()
        viewModel.classify(REVIEW)
        assertTrue("the choice is still saving", question().saving)
        languages.choose(LanguageChoice.Explicit("ja"))
        assertTrue("the language change neither cancels nor finishes the save", question().saving)
        store.gate!!.complete(Unit)
        assertEquals("the answer opens in the new language", "意味 Meaning of 커피", answer().answer.meaning)
        assertEquals("one choice was saved", 1, store.inner.snapshot.state.session?.cursor)
        assertEquals(CardId("g01"), store.inner.snapshot.state.pendingAnswer)
    }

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

    private fun record(id: String) = store.inner.snapshot.state.records[CardId(id)]

    @Test fun undoFromQuestionPendingAndSummary() { // UND-01..04: the three entry points use the same command
        start(FixtureCards.PLACES)
        assertFalse("nothing to undo before the first choice", question().canUndo)
        viewModel.classify(KNOWN)
        assertTrue(question().canUndo)
        viewModel.undo()
        assertEquals(1, question().header.index)
        assertNull("the record made by the undone choice is gone", record("g15"))

        viewModel.classify(REVIEW)
        assertTrue(answer().canUndo)
        viewModel.undo()
        assertEquals(CardId("g15"), question().deck.first().cardId)
        assertNull(store.inner.snapshot.state.pendingAnswer)

        repeat(3) { viewModel.classify(KNOWN) }
        val summary = state as? LearningUiState.Summary ?: error("expected Summary, got $state")
        assertTrue(summary.canUndo)
        viewModel.undo()
        assertEquals("the last photo comes back", 3, question().header.index)
        assertEquals(SessionLifecycle.ACTIVE, store.inner.snapshot.state.session?.lifecycle)
    }

    @Test fun secondUndoRejected() { // UND-05: one Undo per choice
        start(FixtureCards.FOOD)
        viewModel.classify(KNOWN)
        viewModel.classify(KNOWN)
        viewModel.undo()
        val commits = store.inner.commits
        assertFalse(question().canUndo)
        viewModel.undo()
        assertEquals("a second Undo writes nothing", commits, store.inner.commits)
        assertEquals(2, question().header.index)
    }

    @Test fun undoFailureKeepsTheChoice() {
        start(FixtureCards.FOOD)
        viewModel.classify(KNOWN)
        store.inner.failNextCommit = StoreFailure.IO
        viewModel.undo()
        assertEquals(LearningFailure.UNDO, question().failure)
        assertEquals(KNOWN, record("g01")?.status)
        viewModel.retry()
        assertNull(question().failure)
        assertNull(record("g01"))
    }

    @Test fun buttonKnownShowsCheckForFourSeconds() { // FR-26, AC-26
        start(FixtureCards.FOOD)
        viewModel.classify(KNOWN, viaButton = true)
        assertEquals(KnownCheck("커피", "Meaning of 커피"), question().knownCheck)
        main.advanceBy(3_999)
        assertEquals(KnownCheck("커피", "Meaning of 커피"), question().knownCheck)
        main.advanceBy(1)
        assertNull("the check closes after four seconds", question().knownCheck)
    }

    @Test fun knownCheckClosesOnNextChoiceUndoAndLeaving() {
        start(FixtureCards.FOOD)
        viewModel.classify(KNOWN, viaButton = true)
        viewModel.classify(KNOWN, viaButton = false)
        assertNull("a next choice closes it", question().knownCheck)
        viewModel.classify(KNOWN, viaButton = true)
        viewModel.undo()
        assertNull("Undo closes it", question().knownCheck)
        viewModel.classify(KNOWN, viaButton = true)
        viewModel.close()
        assertNull("leaving the screen closes it", question().knownCheck)
    }

    @Test fun didntKnowCorrectsAtomicallyToReview() { // AC-26 through the store
        start(FixtureCards.FOOD)
        viewModel.classify(KNOWN, viaButton = true)
        val commits = store.inner.commits
        viewModel.correctToReview()
        assertEquals("one commit for the whole correction", commits + 1, store.inner.commits)
        val opened = answer()
        assertEquals(CardId("g01"), opened.card.cardId)
        assertEquals(1, opened.header.done)
        val g01 = record("g01")!!
        assertEquals(Triple(1, 0, 1), Triple(g01.level, g01.correctCount, g01.wrongCount))
        assertEquals(1, store.inner.snapshot.state.history.size)
    }

    @Test fun undoAfterCorrectionRestoresBeforeKnown() {
        start(FixtureCards.FOOD)
        viewModel.classify(KNOWN, viaButton = true)
        viewModel.correctToReview()
        viewModel.undo()
        assertEquals(1, question().header.index)
        assertNull(record("g01"))
        assertTrue(store.inner.snapshot.state.history.isEmpty())
    }

    @Test fun lastCardButtonKnownSkipsCheck() {
        start(FixtureCards.PLACES)
        viewModel.classify(KNOWN, viaButton = true)
        viewModel.classify(KNOWN, viaButton = true)
        viewModel.classify(KNOWN, viaButton = true)
        assertTrue("the last choice goes straight to the summary", state is LearningUiState.Summary)
    }

    @Test fun swipeKnownShowsNoCheck() {
        start(FixtureCards.FOOD)
        viewModel.classify(KNOWN, viaButton = false)
        assertNull(question().knownCheck)
        viewModel.classify(REVIEW, viaButton = true)
        viewModel.acknowledgeAnswer()
        assertNull("only I know it shows the check", question().knownCheck)
    }

    @Test fun correctionSaveFailureKeepsKnown() {
        start(FixtureCards.FOOD)
        viewModel.classify(KNOWN, viaButton = true)
        store.inner.failNextCommit = StoreFailure.IO
        viewModel.correctToReview()
        assertEquals(LearningFailure.CORRECT, question().failure)
        assertEquals(KNOWN, record("g01")?.status)
        assertNull(store.inner.snapshot.state.pendingAnswer)
        viewModel.retry()
        assertEquals(CardId("g01"), answer().card.cardId)
        assertEquals(REVIEW, record("g01")?.status)
    }

    @Test fun closePhotoKeepsCard() { // GST-10
        start(FixtureCards.FOOD)
        viewModel.openPhoto()
        assertEquals(CardId("g01"), question().viewer?.cardId)
        viewModel.classify(KNOWN)
        assertEquals("no choice while the photo is open", 0, question().header.done)
        viewModel.closePhoto()
        assertNull(question().viewer)
        assertEquals(CardId("g01"), question().deck.first().cardId)
        assertEquals(1, question().header.index)
    }

    @Test fun homeReviewDiffersFromSessionReview() { // Review All vs this session's REVIEW cards
        start(FixtureCards.SHOPS) // an earlier session leaves g11 to review
        viewModel.classify(REVIEW)
        viewModel.acknowledgeAnswer()
        runBlocking { learning.startSession(SessionRequest.NewInCategory(FixtureCards.PLACES), replaceActive = true) }
        viewModel.classify(REVIEW)
        viewModel.acknowledgeAnswer()
        viewModel.classify(KNOWN)
        viewModel.classify(REVIEW)
        viewModel.acknowledgeAnswer()
        val summary = state as? LearningUiState.Summary ?: error("expected Summary, got $state")
        assertEquals(2, summary.review)
        viewModel.reviewAgain()
        val session = store.inner.snapshot.state.session!!
        assertEquals("only this session's REVIEW cards", listOf("g15", "g20"), session.cardIds.map { it.value })
        assertTrue(session.origin is SessionRequest.Review)
        assertEquals(Route.Learning(session.id), app.route.value)
        assertEquals(CardId("g15"), question().deck.first().cardId)
        val everything = SelectionPolicy.select(FixtureCards.all, store.inner.snapshot.state.records, SessionRequest.Review(ReviewScope.All), 1_000L)
        assertEquals("the home Review also takes the older g11", listOf("g11", "g15", "g20"), everything.map { it.value }.sorted())
    }

    @Test fun summaryCountsExcludeSkipped() {
        start(FixtureCards.PLACES)
        val session = store.inner.snapshot.state.session!!
        runBlocking { learning.submit(LearningCommand.SkipImage(session.id, CardId("g15"))) }
        viewModel.classify(KNOWN)
        viewModel.classify(REVIEW)
        viewModel.acknowledgeAnswer()
        val summary = state as? LearningUiState.Summary ?: error("expected Summary, got $state")
        assertEquals("viewed = known + review", Triple(2, 1, 1), Triple(summary.viewed, summary.known, summary.review))
        assertEquals(1, summary.skipped)
    }

    @Test fun photoErrorBlocksChoiceAndZoomThenRetries() { // ER-06, GST-11
        start(FixtureCards.PLACES)
        viewModel.photoFailed(CardId("g15"))
        assertTrue(question().photoUnavailable)
        viewModel.classify(KNOWN, viaButton = true)
        viewModel.openPhoto()
        assertEquals("no choice on a missing photo", 0, question().header.done)
        assertNull("no zoom either", question().viewer)
        viewModel.retryPhoto()
        assertFalse(question().photoUnavailable)
        viewModel.classify(KNOWN)
        assertEquals(1, question().header.done)
    }

    @Test fun skipAllDoesNotCountAsLearning() { // GST-11, EM-05
        start(FixtureCards.PLACES)
        repeat(3) {
            viewModel.photoFailed(question().deck.first().cardId)
            viewModel.skipPhoto()
        }
        assertEquals(LearningUiState.Empty, state)
        val saved = store.inner.snapshot.state
        assertTrue("skipping records nothing", saved.records.isEmpty())
        assertTrue(saved.history.isEmpty())
        assertEquals(3, saved.session?.exclusions?.size)
    }

    @Test fun skipFailureKeepsTheCard() { // ER-06
        start(FixtureCards.PLACES)
        viewModel.photoFailed(CardId("g15"))
        store.inner.failNextCommit = StoreFailure.IO
        viewModel.skipPhoto()
        assertEquals(LearningFailure.SKIP, question().failure)
        assertEquals(CardId("g15"), question().deck.first().cardId)
        viewModel.retry()
        assertEquals(CardId("g18"), question().deck.first().cardId)
        assertEquals("the skipped photo is not counted", 0, question().header.done)
    }

    @Test fun cancelErrorDoesNotConfirmAnswer() { // ER-02, UI boundary of DB-03
        start(FixtureCards.FOOD)
        viewModel.classify(REVIEW)
        store.inner.failNextCommit = StoreFailure.IO
        viewModel.acknowledgeAnswer()
        val commits = store.inner.commits
        viewModel.cancelFailure()
        assertEquals(commits, store.inner.commits)
        assertEquals("the answer stays open", CardId("g01"), answer().card.cardId)
        viewModel.acknowledgeAnswer()
        assertEquals(CardId("g02"), question().deck.first().cardId)
    }

    @Test fun summaryShowsStreakAndGoal() { // AC-27
        start(FixtureCards.PLACES)
        viewModel.classify(KNOWN)
        viewModel.classify(REVIEW)
        viewModel.acknowledgeAnswer()
        viewModel.classify(KNOWN)
        val summary = state as? LearningUiState.Summary ?: error("expected Summary, got $state")
        assertEquals(1, summary.streak.current)
        assertEquals("three choices today", 3, summary.streak.todayCount)
        assertEquals(7, summary.streak.week.size)
        assertTrue(summary.streak.week.single { it.isToday }.studied)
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
