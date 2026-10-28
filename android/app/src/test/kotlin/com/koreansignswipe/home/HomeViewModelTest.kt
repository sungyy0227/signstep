package com.koreansignswipe.home

import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.ui.home.HomeViewModel
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import com.koreansignswipe.ui.navigation.Route
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val now = 1_000_000_000L
    private val clock = FixedClock(now)

    private class Harness(val store: LearningStore, clock: FixedClock) {
        val app = AppCoordinator(store, FakePreferencesStore()).also { it.goHome() }
        val learning = LearningCoordinator(ExecuteLearningCommand(store, FixtureCatalog(), clock, SequenceIds()))
        val viewModel = HomeViewModel(store, FixtureCatalog(), clock, learning, app, LocalDateProvider.UTC, FakeAppLanguagePort())
    }

    private fun harness(state: LearningState = LearningState.EMPTY) =
        InMemoryLearningStore(VersionedLearning(0L, state)).let { it to Harness(it, clock) }

    private fun record(raw: String, status: com.koreansignswipe.domain.model.LearningStatus, next: Long) =
        CardId(raw) to LearningRecord(CardId(raw), if (status == com.koreansignswipe.domain.model.LearningStatus.REVIEW) 1 else 3,
            next, next - 1, 0, 0, status == com.koreansignswipe.domain.model.LearningStatus.REVIEW)

    @Test fun homeShowsCountsTenSevenThree() {
        val (_, fresh) = harness()
        val state = fresh.viewModel.uiState.value
        assertFalse(state.loading)
        assertEquals(listOf("Food & cafés", "Shops & daily life", "Culture & stays"), state.categories.map { it.name })
        assertEquals(listOf(10, 7, 3), state.categories.map { it.total })
        assertEquals(listOf(10, 7, 3), state.categories.map { it.ready })
        assertEquals(listOf(0, 0, 0), state.categories.map { it.learned })
        assertEquals(Triple(0, 0, 20), Triple(state.learned, state.toReview, state.fresh))

        // g01 known and not due yet, g02 due for review, g11 known and due again.
        val (_, used) = harness(LearningState(records = mapOf(record("g01", KNOWN, now + 1), record("g02", REVIEW, now), record("g11", KNOWN, now))))
        val counted = used.viewModel.uiState.value
        assertEquals(listOf(1, 1, 0), counted.categories.map { it.learned })
        assertEquals(listOf(9, 7, 3), counted.categories.map { it.ready })
        assertEquals(Triple(2, 1, 17), Triple(counted.learned, counted.toReview, counted.fresh))
    }

    @Test fun startOpensTheSavedSession() {
        val (store, home) = harness()
        home.viewModel.start(FixtureCards.FOOD)
        val session = requireNotNull(store.snapshot.state.session)
        assertEquals(FixtureCards.byCategory(FixtureCards.FOOD).map { it.id }, session.cardIds)
        assertEquals(Route.Learning(session.id), home.app.route.value)
    }

    @Test fun continueKeepsFixedOrder() {
        val (store, home) = harness()
        home.viewModel.start(FixtureCards.FOOD)
        val saved = store.snapshot
        home.app.goHome()
        clock.advanceBy(3 * 86_400_000L) // later selection rules would not change a saved session
        val active = requireNotNull(home.viewModel.uiState.value.active)
        assertEquals("Food & cafés", active.categoryName)
        assertEquals(0 to 10, active.done to active.total)
        home.viewModel.continueSession()
        assertEquals(Route.Learning(saved.state.session!!.id), home.app.route.value)
        assertEquals("continue writes nothing", saved, store.snapshot)
    }

    @Test fun replaceCancelPreservesSession() = runBlocking { // DG-02, UND-09
        val (store, home) = harness()
        home.viewModel.start(FixtureCards.FOOD)
        val food = requireNotNull(store.snapshot.state.session)
        home.learning.submit(LearningCommand.Classify(food.id, CardId("g01"), KNOWN))
        home.app.goHome()
        val before = store.snapshot

        home.viewModel.start(FixtureCards.SHOPS)
        assertTrue(home.viewModel.uiState.value.replacePrompt)
        assertEquals(Route.Home, home.app.route.value)
        home.viewModel.cancelReplace()
        assertFalse(home.viewModel.uiState.value.replacePrompt)
        assertEquals("cancel changes nothing", before, store.snapshot)

        home.viewModel.start(FixtureCards.SHOPS)
        home.viewModel.continueSession()
        assertEquals(Route.Learning(food.id), home.app.route.value)
        assertEquals("continue keeps the old order", before, store.snapshot)

        home.app.goHome()
        home.viewModel.start(FixtureCards.SHOPS)
        home.viewModel.confirmReplace()
        val shops = requireNotNull(store.snapshot.state.session)
        assertEquals(SessionRequest.NewInCategory(FixtureCards.SHOPS), shops.origin)
        assertEquals(CardId("g11"), shops.cardIds.first())
        assertEquals("saved choices survive the replacement", before.state.records, store.snapshot.state.records)
        assertEquals(Route.Learning(shops.id), home.app.route.value)
        assertFalse(home.viewModel.uiState.value.replacePrompt)
    }

    @Test fun startFailureKeepsHomeAndRetriesTheSameCommand() { // ER-04
        val (store, home) = harness()
        store.failNextCommit = StoreFailure.IO
        home.viewModel.start(FixtureCards.FOOD)
        assertTrue(home.viewModel.uiState.value.startFailed)
        assertEquals(Route.Home, home.app.route.value)
        assertNull(store.snapshot.state.session)
        home.viewModel.retryStart()
        assertFalse(home.viewModel.uiState.value.startFailed)
        assertEquals(Route.Learning(store.snapshot.state.session!!.id), home.app.route.value)
        assertEquals(1, store.commits)
    }

    @Test fun categoryWithoutReadySignsShowsNoticeAndNoSession() { // EM-01
        val allKnown = FixtureCards.byCategory(FixtureCards.PLACES).associate { record(it.id.value, KNOWN, now + 5) }
        val (store, home) = harness(LearningState(records = allKnown))
        home.viewModel.start(FixtureCards.PLACES)
        assertEquals(FixtureCards.PLACES, home.viewModel.uiState.value.emptyCategory)
        assertNull(store.snapshot.state.session)
        assertEquals(Route.Home, home.app.route.value)
    }

    @Test fun readyUpdatesAtExactDueTime() { // QUIZ-12: the count follows the clock without a new read
        val (_, home) = harness(LearningState(records = mapOf(record("g01", KNOWN, now + 5_000))))
        assertEquals(9, home.viewModel.uiState.value.categories.first().ready)
        clock.advanceBy(4_999)
        main.advanceBy(4_999)
        assertEquals("one millisecond early", 9, home.viewModel.uiState.value.categories.first().ready)
        clock.advanceBy(1)
        main.advanceBy(1)
        assertEquals("ready at the exact due time", 10, home.viewModel.uiState.value.categories.first().ready)
    }

    @Test fun resumeRefreshesReady() {
        val (_, home) = harness(LearningState(records = mapOf(record("g01", KNOWN, now + 5_000))))
        clock.advanceBy(10_000) // e.g. the device slept and the timer did not fire
        home.viewModel.refresh()
        assertEquals(10, home.viewModel.uiState.value.categories.first().ready)
    }

    @Test fun homeReviewStartsEveryReviewCard() {
        val (store, home) = harness(LearningState(records = mapOf(
            record("g02", REVIEW, now + 86_400_000), record("g11", REVIEW, now + 86_400_000), record("g01", KNOWN, now))))
        home.viewModel.startReview()
        val session = requireNotNull(store.snapshot.state.session)
        assertEquals(SessionRequest.Review(ReviewScope.All), session.origin)
        assertEquals("review is allowed before the due time", listOf(CardId("g02"), CardId("g11")), session.cardIds)
        assertEquals(Route.Learning(session.id), home.app.route.value)
    }

    @Test fun reviewWithNothingToReviewExplainsInsteadOfStarting() { // the tile stays tappable; an empty state answers
        val (store, home) = harness(LearningState(records = mapOf(record("g01", KNOWN, now))))
        assertEquals(0, home.viewModel.uiState.value.toReview)
        home.viewModel.startReview()
        assertTrue(home.viewModel.uiState.value.reviewEmpty)
        assertNull("nothing is started or saved", store.snapshot.state.session)
        assertEquals(Route.Home, home.app.route.value)
        home.viewModel.dismissReviewEmpty()
        assertFalse(home.viewModel.uiState.value.reviewEmpty)
        home.viewModel.startReview()
        home.viewModel.quizFromReviewEmpty()
        assertFalse(home.viewModel.uiState.value.reviewEmpty)
        assertEquals("the quiz still works without review words", Route.Quiz, home.app.route.value)
    }

    @Test fun browseOpensAllSignsForTheCategory() {
        val (_, home) = harness()
        home.viewModel.browse(FixtureCards.SHOPS)
        assertEquals(Route.Browse(FixtureCards.SHOPS), home.app.route.value)
    }

    @Test fun homeShowsWeekAndTodayGoal() { // AC-27
        val (store, home) = harness()
        assertEquals(0, home.viewModel.uiState.value.streak.current)
        home.viewModel.start(FixtureCards.PLACES)
        val session = store.snapshot.state.session!!.id
        runBlocking {
            home.learning.submit(LearningCommand.Classify(session, CardId("g15"), KNOWN))
            home.learning.submit(LearningCommand.Classify(session, CardId("g18"), KNOWN))
        }
        val streak = home.viewModel.uiState.value.streak
        assertEquals(1, streak.current)
        assertEquals(2, streak.todayCount)
        assertEquals(8, streak.toGo)
        assertEquals(7, streak.week.size)
        assertTrue(streak.week.single { it.isToday }.studied)
        val active = home.viewModel.uiState.value.active!!
        assertEquals("word 3 of 3 is next", 2 to 3, active.done to active.total)
    }

    @Test fun streakOpensTheCalendar() {
        val (_, home) = harness()
        home.viewModel.openStreak()
        assertEquals(Route.Streak, home.app.route.value)
    }

    @Test fun readFailureBlocksLearning() {
        val inner = InMemoryLearningStore()
        val broken = object : LearningStore by inner {
            override fun observe() = flowOf(ReadLearningResult.Unavailable(StoreFailure.CORRUPTED))
        }
        val home = Harness(broken, clock)
        assertTrue(home.viewModel.uiState.value.readFailure)
        home.viewModel.start(FixtureCards.FOOD)
        assertEquals(0, inner.commits)
        assertEquals(Route.Home, home.app.route.value)
    }
}
