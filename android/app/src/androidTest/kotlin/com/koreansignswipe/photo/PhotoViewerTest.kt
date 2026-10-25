package com.koreansignswipe.photo

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.geometry.Offset
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** SC-09 / GST-10: the full photo opens from a tap or Expand, zooms, and closing keeps the same card unclassified. */
@HiltAndroidTest
class PhotoViewerTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun saved(): VersionedLearning = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
    private fun viewerOpen() = compose.onAllNodes(hasTestTag("photo-viewer")).fetchSemanticsNodes().isNotEmpty()

    private fun startFood() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
    }

    @Test fun expandZoomsByFiftyPointsAndResets() {
        startFood()
        compose.onNodeWithContentDescription("Expand photo").performClick()
        compose.waitForText("100%")
        compose.onNodeWithContentDescription("Zoom out").assertExists()
        repeat(2) { compose.onNodeWithContentDescription("Zoom in").performClick() }
        compose.waitForText("200%")
        repeat(10) { compose.onNodeWithContentDescription("Zoom in").performClick() }
        compose.waitForText("400%")
        compose.onNodeWithContentDescription("Reset view").performClick()
        compose.waitForText("100%")
    }

    @Test fun pinchNeverClassifies() { // GST-10
        startFood()
        val revision = saved().revision
        compose.onNodeWithTag("deck-front").performClick()
        compose.waitUntil(5_000) { viewerOpen() }
        compose.onNodeWithTag("zoom-canvas").performTouchInput {
            pinch(center - Offset(40f, 0f), center - Offset(200f, 0f), center + Offset(40f, 0f), center + Offset(200f, 0f))
        }
        compose.onNodeWithTag("zoom-canvas").performTouchInput { swipeRight() }
        compose.onNodeWithTag("zoom-canvas").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("zoom gestures save nothing", revision, saved().revision)
    }

    @Test fun closePhotoKeepsCard() {
        startFood()
        compose.onNodeWithContentDescription("Expand photo").performClick()
        compose.waitUntil(5_000) { viewerOpen() }
        compose.onNodeWithContentDescription("Close photo").performClick()
        compose.waitUntil(5_000) { !viewerOpen() }
        compose.onNodeWithText("1 / 10").assertExists()
        compose.onNodeWithTag("scene-g01", useUnmergedTree = true).assertExists()
        assertEquals(0, saved().state.session?.cursor)

        compose.onNodeWithContentDescription("Expand photo").performClick()
        compose.waitUntil(5_000) { viewerOpen() }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) { !viewerOpen() }
        compose.onNodeWithText("1 / 10").assertExists()
    }
}
