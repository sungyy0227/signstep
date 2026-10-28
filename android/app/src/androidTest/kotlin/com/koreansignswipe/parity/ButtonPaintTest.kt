package com.koreansignswipe.parity

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Buttons that turn enabled after the screen first draws must still paint their fill. On Android 8 the quiz's
 * Start quiz and home's Field missions were drawn as bare white once their data loaded (the label was there and
 * tappable, the fill was not), so this reads the real pixels instead of the semantics tree.
 */
@HiltAndroidTest
class ButtonPaintTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Before fun inject() = hilt.inject()

    /** Share of the button's pixels that are not the white page: a painted fill covers most of it. */
    private fun painted(node: SemanticsNodeInteraction): Float {
        compose.waitForIdle()
        val pixels = node.captureToImage().toPixelMap()
        var filled = 0
        for (x in 0 until pixels.width) for (y in 0 until pixels.height) if (pixels[x, y] != Color.White) filled++
        return filled.toFloat() / (pixels.width * pixels.height)
    }

    @Test
    fun startQuizPaintsItsFill() {
        compose.passOnboarding()
        compose.onNodeWithText("Quiz").performScrollTo().performClick()
        compose.waitForText("Start quiz")
        val share = painted(compose.onNode(hasText("Start quiz") and hasClickAction()))
        assertTrue("Start quiz is painted (${share})", share > 0.8f)
    }

    @Test
    fun homeButtonsBelowTheFoldPaintTheirFill() {
        compose.passOnboarding()
        val missions = compose.onNode(hasText("Field missions") and hasClickAction()).performScrollTo()
        val share = painted(missions)
        assertTrue("Field missions is painted (${share})", share > 0.8f)
    }
}
