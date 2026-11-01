package com.koreansignswipe.lifecycle

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * UND-06, UI-02/03/04 on the real Activity: Back follows SRS 8.2, and recreating the Activity (rotation,
 * size, locale) keeps the screen, the card, the pending answer, Undo and the My words filter. Process death
 * is not this test: `ActivityScenario.recreate` keeps the process, see tools/verify-process-death.ps1.
 */
@HiltAndroidTest
class RecreationTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun recreate() {
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    private fun pending() = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning.state.pendingAnswer }

    @Test fun pendingBackDoesNotAcknowledge() { // UI-03
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()
        compose.waitForText("Got it, next sign")
        val waiting = pending()
        assertNotNull(waiting)
        pressBack()
        pressBack()
        compose.onNodeWithText("Got it, next sign").assertExists()
        assertEquals("Back is not a confirmation", waiting, pending())
        recreate() // UI-04: the popup survives recreation too
        compose.waitForText("Got it, next sign")
        assertEquals(waiting, pending())
    }

    @Test fun recreateKeepsUndoAndFilter() { // UND-06, UI-04
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("2 / 10")
        recreate()
        compose.waitForText("2 / 10")
        compose.onNodeWithText("Undo").assertIsEnabled().performClick()
        compose.waitForText("1 / 10")

        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("2 / 10")
        pressBack() // SC-04 → home, the session stays
        compose.waitForHome()
        compose.waitForText("Continue learning")

        compose.onNodeWithText("My words").performClick()
        compose.waitForText("Known 1")
        compose.onNodeWithText("Known 1").performClick()
        recreate()
        compose.waitForText("Known 1")
        compose.onNodeWithText("Known 1").assertIsSelected()
        pressBack() // SC-06 → home
        compose.waitForHome()
    }

    @Test fun photoDetailSettingsAndReplayBack() { // UI-02
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("Expand photo").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("photo-viewer")).fetchSemanticsNodes().isNotEmpty() }
        pressBack() // only the viewer closes
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("photo-viewer")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("1 / 10").assertExists()
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("2 / 10")
        pressBack()
        compose.waitForHome()

        compose.onNodeWithText("My words").performClick()
        compose.waitForText("Known 1")
        compose.onNodeWithText("Known 1").performClick()
        compose.waitForText("게스트하우스")
        compose.onNodeWithText("게스트하우스").performClick()
        compose.waitForText("Memory level")
        pressBack() // SC-07 → the same filter of SC-06
        compose.waitForText("Known 1")
        compose.onNodeWithText("Known 1").assertIsSelected()

        compose.onNodeWithText("Settings").performClick()
        compose.waitForText("How swiping works")
        compose.onNodeWithText("How swiping works").performScrollTo().performClick()
        compose.waitForText("Read the sign.\nSwipe your answer.")
        pressBack() // the replay → Settings
        compose.waitForText("Korean playback speed")
        pressBack() // Settings → home
        compose.waitForHome()
    }
}
