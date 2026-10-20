package com.koreansignswipe.bootstrap

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.koreansignswipe.domain.port.EpochClock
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

    @Test fun launchShowsPrototypeThemeAndFirstScene() {
        compose.onNodeWithText("A street.\nA sign.\nA little Korean.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Korean storefront sign in an Ikseon-dong alley").assertIsDisplayed()
        val paper = compose.onNodeWithTag("intro-paper").captureToImage().toPixelMap()[2, 2]
        assertEquals(250, (paper.red * 255).toInt())
        assertEquals(248, (paper.green * 255).toInt())
        assertEquals(242, (paper.blue * 255).toInt())
        val photo = compose.onNodeWithTag("first-scene").captureToImage().toPixelMap()
        val colors = mutableSetOf<Int>()
        for (x in 0 until photo.width step 12) for (y in 0 until photo.height step 12) {
            colors += photo[x, y].hashCode()
        }
        assertTrue("The first scene must render a photograph, not a flat placeholder", colors.size > 32)
    }

    @Test fun productionGraphProvidesEpochClock() {
        val before = System.currentTimeMillis()
        val now = clock.nowMs()
        assertTrue(now in before..System.currentTimeMillis())
    }
}
