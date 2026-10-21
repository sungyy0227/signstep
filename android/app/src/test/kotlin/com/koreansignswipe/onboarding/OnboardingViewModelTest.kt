package com.koreansignswipe.onboarding

import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.ui.onboarding.OnboardingViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val preferences = FakePreferencesStore()
    private val app = AppCoordinator(InMemoryLearningStore(), preferences)
    private val viewModel = OnboardingViewModel(preferences, app)

    @Test fun firstLaunchRequiresOnboardingSave() = runBlocking { // UI-01
        app.resolve()
        assertEquals(Route.Onboarding(replay = false), app.route.value)
        preferences.failNextWrite = StoreFailure.IO
        viewModel.done(replay = false)
        assertTrue(viewModel.uiState.value.saveFailed)
        assertEquals("a failed save keeps the guide on screen", Route.Onboarding(replay = false), app.route.value)
        assertFalse(preferences.snapshot.onboardingComplete)
        viewModel.done(replay = false)
        assertTrue(preferences.snapshot.onboardingComplete)
        assertEquals(VoiceId.TYPECAST, preferences.snapshot.selectedVoiceId)
        assertFalse(viewModel.uiState.value.saveFailed)
        assertEquals(Route.Home, app.route.value)
    }

    @Test fun replayDoneReturnsToSettingsWithoutWriting() {
        app.replayOnboarding()
        viewModel.done(replay = true)
        assertEquals(Route.Settings, app.route.value)
        assertEquals(0, preferences.writes)
    }

    @Test fun cancelHidesTheErrorWithoutSaving() {
        preferences.failNextWrite = StoreFailure.IO
        viewModel.done(replay = false)
        viewModel.dismissError()
        assertFalse(viewModel.uiState.value.saveFailed)
        assertFalse(preferences.snapshot.onboardingComplete)
    }
}
