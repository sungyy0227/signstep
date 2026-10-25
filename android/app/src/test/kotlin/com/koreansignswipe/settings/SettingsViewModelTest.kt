package com.koreansignswipe.settings

import com.koreansignswipe.domain.application.ChangeVoice
import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.application.PreferencesCoordinator
import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FakeSpeech
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.platform.locale.AppLanguageState
import com.koreansignswipe.platform.locale.LanguageChoice
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.ui.settings.SettingsViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** SC-08 reset (DG-03, UND-10, ER-09) and How swiping works. */
class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val store = InMemoryLearningStore()
    private val preferences = FakePreferencesStore(AppPreferences(onboardingComplete = true, selectedVoiceId = VoiceId.GEMINI))
    private val app = AppCoordinator(store, preferences).also { it.openSettings() }
    private val learning = LearningCoordinator(ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(1_000L), SequenceIds()))
    private val coordinator = PreferencesCoordinator(preferences)
    private val languages = FakeAppLanguagePort(device = listOf("en-US"))
    private val viewModel by lazy {
        SettingsViewModel(store, learning, app, coordinator, FixtureCatalog(), ChangeVoice(coordinator, FakeSpeech()), languages)
    }
    private val ui get() = viewModel.uiState.value

    private fun studySomething() = runBlocking { learning.startSession(SessionRequest.NewInCategory(FixtureCards.FOOD)) }

    @Test fun languageChoiceGoesToThePlatformOnly() { // FR-24, LOC-03/04, AP-07
        studySomething()
        val learningBefore = store.snapshot
        val commits = store.commits
        assertEquals(AppLanguageState(LanguageChoice.System, "en"), viewModel.language.value)
        viewModel.chooseLanguage(LanguageChoice.Explicit("ja"))
        assertEquals(AppLanguageState(LanguageChoice.Explicit("ja"), "ja"), viewModel.language.value)
        viewModel.chooseLanguage(LanguageChoice.System)
        assertEquals(AppLanguageState(LanguageChoice.System, "en"), viewModel.language.value)
        assertEquals("nothing goes into the learning database", learningBefore, store.snapshot)
        assertEquals(commits, store.commits)
        assertEquals("nor into the preferences", 0, preferences.writes)
    }

    @Test fun resetKeepsTheLanguage() { // UI-12, AC-14
        studySomething()
        viewModel.chooseLanguage(LanguageChoice.Explicit("ja"))
        viewModel.requestReset()
        viewModel.confirmReset()
        assertEquals(LearningState.EMPTY, store.snapshot.state)
        assertEquals(listOf<LanguageChoice>(LanguageChoice.Explicit("ja")), languages.choices)
        assertEquals("ja", viewModel.language.value.shown)
    }

    @Test fun resetNeedsSomethingToReset() { // UI-07
        assertFalse("nothing to reset on a fresh install", ui.canReset)
        studySomething()
        assertTrue(ui.canReset)
    }

    @Test fun resetCancelChangesNothing() { // UND-10
        studySomething()
        val before = store.snapshot
        viewModel.requestReset()
        assertTrue(ui.confirmReset)
        viewModel.cancelReset()
        assertFalse(ui.confirmReset)
        assertEquals(before, store.snapshot)
    }

    @Test fun resetKeepsOnboardingAndVoice() { // UND-10, UI-12
        studySomething()
        val prefs = preferences.snapshot
        viewModel.requestReset()
        viewModel.confirmReset()
        assertEquals(LearningState.EMPTY, store.snapshot.state)
        assertEquals("only learning is cleared", prefs, preferences.snapshot)
        assertEquals(0, preferences.writes)
        assertTrue(ui.resetDone)
        assertFalse(ui.canReset)
        assertNull(learning.undoToken.value)
    }

    @Test fun resetFailureKeepsRecordsAndRetries() { // ER-09
        studySomething()
        val before = store.snapshot
        store.failNextCommit = StoreFailure.IO
        viewModel.requestReset()
        viewModel.confirmReset()
        assertTrue(ui.resetFailed)
        assertEquals(before, store.snapshot)
        viewModel.retryReset()
        assertFalse(ui.resetFailed)
        assertEquals(LearningState.EMPTY, store.snapshot.state)
    }

    @Test fun unreadableLearningCanStillBeReset() { // ER-05
        store.damaged = StoreFailure.CORRUPTED
        assertTrue(ui.readFailure)
        assertTrue("reset is the way out of damage", ui.canReset)
        viewModel.requestReset()
        viewModel.confirmReset()
        assertNull(store.damaged)
        assertFalse(ui.readFailure)
        assertEquals(LearningState.EMPTY, store.snapshot.state)
    }

    @Test fun gradingIsAPreferenceResetKeeps() { // MCQ-12
        viewModel.chooseGrading(QuizGrading.CHECK)
        assertEquals(QuizGrading.CHECK, ui.grading)
        studySomething()
        viewModel.requestReset()
        viewModel.confirmReset()
        assertEquals(QuizGrading.CHECK, preferences.snapshot.quizGrading)
    }

    @Test fun howSwipingWorksReplaysTheGuide() {
        viewModel.howSwipingWorks()
        assertEquals(Route.Onboarding(replay = true), app.route.value)
    }
}
