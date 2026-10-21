package com.koreansignswipe.navigation

import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.Route
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Cold-start routing (PRD 4.2/8.1) on top of ResumePolicy. */
class AppCoordinatorTest {
    private val s1 = SessionId("s1")
    private val active = (LearningReducer.reduce(LearningState.EMPTY,
        LearningCommand.StartSession(SessionRequest.NewInCategory(FixtureCards.FOOD), listOf(CardId("g01"), CardId("g02"))), 1L, s1)
        as TransitionResult.Applied).next
    private val pending = (LearningReducer.reduce(active, LearningCommand.Classify(s1, CardId("g01"), REVIEW), 1L, null)
        as TransitionResult.Applied).next

    private fun resolved(state: LearningState, onboarded: Boolean, store: InMemoryLearningStore = InMemoryLearningStore(VersionedLearning(1L, state))) =
        AppCoordinator(store, FakePreferencesStore(AppPreferences(onboardingComplete = onboarded))).also { runBlocking { it.resolve() } }

    @Test fun firstInstallOpensOnboardingThenHome() {
        assertEquals(Route.Onboarding(replay = false), resolved(LearningState.EMPTY, onboarded = false).route.value)
        assertEquals(Route.Home, resolved(LearningState.EMPTY, onboarded = true).route.value)
        assertEquals("an active session waits behind Continue", Route.Home, resolved(active, onboarded = true).route.value)
    }

    @Test fun unconfirmedAnswerReopensItsSession() {
        assertEquals(Route.Learning(s1), resolved(pending, onboarded = true).route.value)
        assertEquals(Route.Learning(s1), resolved(pending, onboarded = false).route.value)
    }

    @Test fun readFailureLandsOnRestrictedHomeAndRetryClearsIt() {
        val store = InMemoryLearningStore().apply { failNextRead = StoreFailure.CORRUPTED }
        val app = resolved(LearningState.EMPTY, onboarded = false, store = store)
        assertEquals(Route.Home, app.route.value)
        assertEquals(StoreFailure.CORRUPTED, app.readFailure.value)
        runBlocking { app.resolve() }
        assertNull(app.readFailure.value)
        assertEquals(Route.Onboarding(replay = false), app.route.value)
    }
}
