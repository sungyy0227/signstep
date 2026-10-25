package com.koreansignswipe.lifecycle

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.KoreanSpeechPort
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** AUD-10/11, UI-10 on the real player: leaving the app or losing audio focus stops the clip, and it never comes back by itself. */
@HiltAndroidTest
class InterruptionTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var speech: KoreanSpeechPort
    @Inject lateinit var catalog: CatalogPort

    @Before fun inject() = hilt.inject()

    /** The longest bundled clip (Kore, g18, about 4 s), so there is time to interrupt it. */
    private fun playLongClip() = runBlocking {
        val clip = catalog.availableAudio(VoiceId.GEMINI, CardId("g18")) as AudioAvailability.Available
        speech.play(clip.asset, "interrupted")
        compose.waitUntil(10_000) { speech.state.value is PlaybackState.Playing }
    }

    private fun stillSilentAfter(ms: Long) {
        Thread.sleep(ms)
        assertEquals("nothing resumes by itself", PlaybackState.Idle, speech.state.value)
    }

    @Test fun backgroundStopsWithoutResume() { // home key, recents, lock: the activity stops
        playLongClip()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        // Well before the 4 s clip could end by itself.
        compose.waitUntil(1_000) { speech.state.value == PlaybackState.Idle }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        stillSilentAfter(1_500)
    }

    @Test fun focusLossNeverAutoResumes() { // another app takes the audio, then gives it back
        val audio = InstrumentationRegistry.getInstrumentation().targetContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        for (gain in listOf(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, AudioManager.AUDIOFOCUS_GAIN)) {
            playLongClip()
            val request = AudioFocusRequest.Builder(gain)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setOnAudioFocusChangeListener { }
                .build()
            assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, audio.requestAudioFocus(request))
            compose.waitUntil(1_000) { speech.state.value == PlaybackState.Idle }
            audio.abandonAudioFocusRequest(request) // the app regains focus
            stillSilentAfter(1_500)
        }
    }
}
