package com.koreansignswipe.guidance

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.hasTestTag
import androidx.test.espresso.Espresso.pressBack
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class FeatureGuidesTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var guides: TestGuideStore
    @Inject lateinit var learning: LearningStore

    @Before fun prepare() { hilt.inject(); guides.seen.clear() }
    private fun waitForGuide() = compose.waitUntil(5_000) {
        compose.onAllNodes(hasTestTag("feature-guide")).fetchSemanticsNodes().isNotEmpty()
    }
    private fun openQuiz() = compose.onNodeWithContentDescription("Quiz").performScrollTo().performClick()

    @Test fun skipIsRememberedAcrossReentryAndRecreationWithoutChangingLearning() {
        compose.passOnboarding()
        val before = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
        openQuiz()
        waitForGuide()
        compose.onNodeWithTag("guide-skip").performClick()
        compose.waitForText("Start quiz")
        assertTrue(FeatureGuide.QUIZ in guides.seen)
        pressBack()
        compose.waitForHome()
        openQuiz()
        compose.waitForText("Start quiz")
        compose.onNodeWithTag("feature-guide").assertDoesNotExist()
        compose.activityRule.scenario.recreate()
        compose.waitForText("Start quiz")
        compose.onNodeWithTag("feature-guide").assertDoesNotExist()
        assertEquals(before, runBlocking { (learning.read() as ReadLearningResult.Loaded).learning })
    }

    @Test fun settingsReplaysAGuideWithoutOpeningTheFeature() {
        compose.passOnboarding()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Feature guides").performScrollTo().performClick()
        compose.onNodeWithTag("guide-replay-INTERPRET").performScrollTo().performClick()
        waitForGuide()
        compose.onNodeWithTag("guide-done").performClick()
        compose.waitForText("Korean playback speed")
        compose.onNodeWithTag("feature-guide").assertDoesNotExist()
        assertTrue(FeatureGuide.INTERPRET in guides.seen)
    }

    @Test fun wordsAndSavedSignsHaveSeparateFirstVisitsAndBackAcknowledgesTheGuide() {
        compose.passOnboarding()
        compose.onNodeWithText("My words").performClick()
        waitForGuide()
        compose.onNodeWithTag("guide-done").performClick()
        compose.onNodeWithText("Saved Signs").performClick()
        waitForGuide()
        pressBack()
        compose.waitForText("No saved signs yet")
        assertTrue(FeatureGuide.WORDS in guides.seen)
        assertTrue(FeatureGuide.SAVED_SIGNS in guides.seen)
        compose.onNodeWithText("Learning Words").performClick()
        compose.onNodeWithTag("feature-guide").assertDoesNotExist()
    }
}
