package com.koreansignswipe.settings

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.data.storage.RoomPreferencesStore
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.KoreanSpeechPort
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** SC-08 on the real APK, Room and Media3: 부끄 by default, Kore chosen, its coffee sample, then Kore in the answer (AUD-01/02/04/05). */
@HiltAndroidTest
class VoiceSettingsTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var speech: KoreanSpeechPort
    @Inject lateinit var database: SignSwipeDatabase

    @Before fun inject() = hilt.inject()

    private fun savedVoice() = runBlocking {
        (RoomPreferencesStore(database).observe().first() as PreferencesResult.Loaded).preferences.selectedVoiceId
    }

    /** The voice chip; the same name also shows as the Listen status. */
    private fun chip(name: String) = compose.onNode(hasText(name) and hasClickAction())

    // Room can commit before the coverage-backed settings state has reached Compose.
    private fun waitForSelectedVoice(voice: VoiceId, label: String) {
        compose.waitUntil(5_000) {
            savedVoice() == voice && runCatching { chip(label).assertIsSelected() }.isSuccess
        }
    }

    private fun openSettings() {
        compose.onNodeWithText("Settings").performClick()
        compose.waitForText("Korean playback speed")
    }

    @Test fun koreIsChosenSampledAndUsedInTheAnswer() {
        compose.passOnboarding()
        openSettings()
        chip("Normal · 1×").assertIsSelected()
        chip("Slow · 0.8×").assertIsNotSelected()

        chip("Slow · 0.8×").performClick()
        waitForSelectedVoice(VoiceId.GEMINI, "Slow · 0.8×")
        chip("Slow · 0.8×").assertIsSelected()
        assertEquals("choosing does not play", PlaybackState.Idle, speech.state.value)

        compose.onNodeWithContentDescription("Listen to 커피").performScrollTo().performClick()
        compose.waitUntil(10_000) { speech.state.value is PlaybackState.Playing }
        val playing = speech.state.value as PlaybackState.Playing
        assertEquals(VoiceId.GEMINI to CardId("g01"), playing.voiceId to playing.cardId)

        chip("Normal · 1×").performClick() // switching stops the Kore clip
        compose.waitUntil(5_000) { speech.state.value == PlaybackState.Idle }
        waitForSelectedVoice(VoiceId.TYPECAST, "Normal · 1×")
        chip("Slow · 0.8×").performClick()
        waitForSelectedVoice(VoiceId.GEMINI, "Slow · 0.8×")

        compose.onNodeWithText("Learn").performClick()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()
        compose.waitForText("Got it, next sign")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Slow · 0.8×")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Listen to 커피").performScrollTo().performClick()
        compose.waitUntil(10_000) { (speech.state.value as? PlaybackState.Playing)?.voiceId == VoiceId.GEMINI }
    }
}
