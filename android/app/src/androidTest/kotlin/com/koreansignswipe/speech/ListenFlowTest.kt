package com.koreansignswipe.speech

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.port.KoreanSpeechPort
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The answer's Listen plays the bundled clip in the default voice, ends by itself, stops on Stop and on leaving (AUD-08/10/14). */
@HiltAndroidTest
class ListenFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var speech: KoreanSpeechPort

    @Before fun inject() = hilt.inject()

    private val listen = hasContentDescription("Listen to", substring = true)

    private fun openAnswer() {
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        assertEquals("nothing plays by itself", PlaybackState.Idle, speech.state.value)
        compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()
        compose.waitForText("Got it, next sign")
        compose.waitForText("Normal · 1×")
        assertEquals("the answer does not autoplay", PlaybackState.Idle, speech.state.value)
    }

    @Test fun listenPlaysToTheEndAndAgain() {
        openAnswer()
        repeat(2) {
            compose.onNode(listen).performScrollTo().performClick()
            compose.waitUntil(10_000) { speech.state.value is PlaybackState.Playing }
            compose.waitUntil(15_000) { speech.state.value == PlaybackState.Idle } // the clip reached its end
            compose.waitForText("Normal · 1×")
        }
    }

    @Test fun stopAndLeavingSilenceTheClip() {
        openAnswer()
        compose.onNode(listen).performScrollTo().performClick()
        compose.waitForText("Stop audio")
        compose.onNodeWithText("Stop audio").performClick()
        compose.waitForText("Listen")
        assertEquals(PlaybackState.Idle, speech.state.value)

        compose.onNode(listen).performScrollTo().performClick()
        compose.waitUntil(10_000) { speech.state.value !is PlaybackState.Idle }
        compose.onNodeWithText("Got it, next sign").performClick()
        compose.waitForText("2 / 10")
        compose.waitUntil(5_000) { speech.state.value == PlaybackState.Idle }
        assertTrue(speech.state.value == PlaybackState.Idle)
    }
}
