package com.koreansignswipe.recovery

import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.ui.home.HomeViewModel
import com.koreansignswipe.ui.learning.LearningUiState
import com.koreansignswipe.ui.learning.LearningViewModel
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import com.koreansignswipe.ui.navigation.Route
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** ER-05 / DB-11: a read failure never becomes empty learning; Try again picks up exactly where it was. */
class ReadRecoveryTest {
    @get:Rule val main = MainDispatcherRule()

    private val store = InMemoryLearningStore()
    private val preferences = FakePreferencesStore(AppPreferences(onboardingComplete = true))
    private val clock = FixedClock(1_000L)
    private val app = AppCoordinator(store, preferences)
    private val learning = LearningCoordinator(ExecuteLearningCommand(store, FixtureCatalog(), clock, SequenceIds()))

    @Test fun readRetryRestoresPendingThenNext() = runBlocking {
        val session = learning.startSession(SessionRequest.NewInCategory(FixtureCards.FOOD)).let { store.snapshot.state.session!!.id }
        learning.submit(LearningCommand.Classify(session, CardId("g01"), LearningStatus.REVIEW))
        store.damaged = StoreFailure.CORRUPTED
        app.resolve()
        assertEquals("a read failure opens the restricted home", Route.Home, app.route.value)
        val home = HomeViewModel(store, FixtureCatalog(), clock, learning, app, LocalDateProvider.UTC, FakeAppLanguagePort())
        assertTrue(home.uiState.value.readFailure)
        home.retryRead()
        assertTrue("still damaged: still the error, nothing written", home.uiState.value.readFailure)
        assertEquals(Route.Home, app.route.value)

        store.damaged = null // e.g. storage became readable again
        home.retryRead()
        assertEquals("the unconfirmed answer comes first", Route.Learning(session), app.route.value)
        val screen = LearningViewModel(store, FixtureCatalog(), preferences, learning, app, clock, LocalDateProvider.UTC, FakeAppLanguagePort())
        assertEquals(CardId("g01"), (screen.uiState.value as LearningUiState.AnswerPending).card.cardId)
        screen.acknowledgeAnswer()
        assertEquals(CardId("g02"), (screen.uiState.value as LearningUiState.Question).deck.first().cardId)
    }

    @Test fun homeResetLeavesTheReadError() {
        store.damaged = StoreFailure.UNSUPPORTED_SCHEMA
        val home = HomeViewModel(store, FixtureCatalog(), clock, learning, app.also { runBlocking { it.resolve() } }, LocalDateProvider.UTC, FakeAppLanguagePort())
        assertTrue(home.uiState.value.readFailure)
        home.requestReset()
        assertTrue(home.uiState.value.confirmReset)
        home.confirmReset()
        assertFalse(home.uiState.value.readFailure)
        assertFalse(home.uiState.value.confirmReset)
        assertEquals(20, home.uiState.value.fresh)
    }
}
