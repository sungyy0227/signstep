package com.koreansignswipe.bootstrap

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class LaunchTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var clock: EpochClock
    @Before fun inject() = hilt.inject()

    /** Design baseline: the confirmed design (2026-10-24, white ground #ffffff), replacing the Warm #fbf7f0 of Phase 4. */
    @Test fun launchShowsPrototypeThemeAndFirstScene() {
        compose.waitForText("Read the sign.\nSwipe your answer.")
        compose.onNodeWithText("Read the sign.\nSwipe your answer.").assertIsDisplayed()
        // On the first launch after a cold emulator boot the photo is laid out a moment after the text (seen on API 26).
        compose.waitUntil(10_000) {
            runCatching { compose.onNodeWithContentDescription("Example street scene with a Korean sign").assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithContentDescription("Example street scene with a Korean sign").assertIsDisplayed()
        compose.onNodeWithText("You know it. Hold to check the meaning.").assertIsDisplayed()
        val background = compose.onNodeWithTag("screen-background").captureToImage().toPixelMap()[2, 2]
        assertEquals(255, (background.red * 255).toInt())
        assertEquals(255, (background.green * 255).toInt())
        assertEquals(255, (background.blue * 255).toInt())
        compose.waitUntil(5_000) { photoColors() > 32 }
        assertTrue("The first scene must render a photograph, not a flat placeholder", photoColors() > 32)
    }

    @Test fun productionGraphProvidesEpochClock() {
        val before = System.currentTimeMillis()
        val now = clock.nowMs()
        assertTrue(now in before..System.currentTimeMillis())
    }

    private fun photoColors(): Int {
        val photo = compose.onNodeWithTag("scene-g01").captureToImage().toPixelMap()
        val colors = mutableSetOf<Int>()
        for (x in 0 until photo.width step 12) for (y in 0 until photo.height step 12) colors += photo[x, y].hashCode()
        return colors.size
    }
}
