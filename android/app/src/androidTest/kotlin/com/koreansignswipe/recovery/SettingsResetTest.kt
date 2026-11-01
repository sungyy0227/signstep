package com.koreansignswipe.recovery

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** SC-08 / DG-03 / UND-10 on the real APK: Reset clears learning only, after an explicit confirmation. */
@HiltAndroidTest
class SettingsResetTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore
    @Inject lateinit var preferences: PreferencesStore

    @Before fun inject() = hilt.inject()

    @Test fun resetKeepsOnboardingAndVoice() {
        compose.passOnboarding()
        compose.onNodeWithText("Settings").performClick()
        compose.waitForText("No learning progress to reset.")
        compose.onNodeWithText("Reset learning progress").assertIsNotEnabled()

        compose.onNodeWithText("Learn").performClick()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("2 / 10")
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()

        val prefs = runBlocking { preferences.observe().first() }
        compose.onNodeWithText("Settings").performClick()
        compose.waitForText("Reset learning progress")
        compose.onNodeWithText("Reset learning progress").performClick()
        compose.waitForText("Reset learning progress?")
        compose.onNodeWithTag("confirm-reset").performClick()
        compose.waitForText("Learning progress reset.")
        assertEquals(LearningState.EMPTY, (runBlocking { learning.read() } as ReadLearningResult.Loaded).learning.state)
        assertEquals("guide and voice stay", prefs, runBlocking { preferences.observe().first() })
        assertTrue((prefs as PreferencesResult.Loaded).preferences.onboardingComplete)

        compose.onNodeWithText("How swiping works").performClick()
        compose.waitForText("Read the sign.\nSwipe your answer.")
        compose.onNodeWithText("Done").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("How swiping works")).fetchSemanticsNodes().isNotEmpty() }
    }
}
