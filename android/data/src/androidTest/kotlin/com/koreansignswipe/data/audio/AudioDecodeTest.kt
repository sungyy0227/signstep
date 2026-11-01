package com.koreansignswipe.data.audio

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.media3.common.Player
import com.koreansignswipe.data.catalog.AndroidAssetSource
import com.koreansignswipe.data.catalog.BundledCatalogAdapter
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.model.VoiceId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.withContext

/** AUD-08/12/14 with the real MP3/WAV decoders on the device, offline. */
@RunWith(AndroidJUnit4::class)
class AudioDecodeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val catalog = BundledCatalogAdapter(AndroidAssetSource(context.assets), Dispatchers.IO)
    private val speech = Media3SpeechAdapter(context)

    @After fun release() = runBlocking { speech.release() }

    private suspend fun clip(voice: VoiceId, card: String): AudioAssetRef =
        (catalog.availableAudio(voice, CardId(card)) as? AudioAvailability.Available)?.asset ?: error("$voice $card must be bundled")

    private suspend fun waitFor(timeoutMs: Long, check: (PlaybackState) -> Boolean) = withTimeout(timeoutMs) { speech.state.first(check) }

    @Test fun allThirtyClipsDecodeOfflineAtBothSpeeds() = runBlocking { // AUD-14
        val cards = (catalog.readCards() as CatalogResult.Loaded).catalog.cards
        assertEquals(30, cards.size)
        var played = 0
        for (card in cards) for (voice in VoiceId.SUPPORTED) {
            val asset = clip(voice, card.id.value)
            speech.play(asset, "$voice-${card.id}")
            waitFor(10_000) { it is PlaybackState.Playing && it.requestId == "$voice-${card.id}" }
            waitFor(15_000) { it == PlaybackState.Idle } // reached the end on its own
            played++
        }
        assertEquals(60, played)
    }

    /** Inspect the actual player, so a correct domain value alone cannot hide an adapter regression. */
    @Test fun slowPlaybackKeepsPitchAndNormalResetsTheSpeed() = runBlocking {
        suspend fun parameters() = withContext(Dispatchers.Main) {
            val field = Media3SpeechAdapter::class.java.getDeclaredField("player").apply { isAccessible = true }
            (field.get(speech) as Player).playbackParameters
        }
        speech.play(clip(VoiceId.GEMINI, "g06"), "slow")
        waitFor(10_000) { it is PlaybackState.Playing }
        assertEquals(0.8f, parameters().speed, 0f)
        assertEquals(1f, parameters().pitch, 0f)
        speech.play(clip(VoiceId.TYPECAST, "g06"), "normal")
        waitFor(10_000) { it is PlaybackState.Playing && it.requestId == "normal" }
        assertEquals(1f, parameters().speed, 0f)
        assertEquals(1f, parameters().pitch, 0f)
    }

    @Test fun replayStartsAtZero() = runBlocking { // AUD-08
        val asset = clip(VoiceId.GEMINI, "g06") // the longest word, 비빔밥
        speech.play(asset, "first")
        waitFor(10_000) { it is PlaybackState.Playing }
        delay(500)
        assertTrue("time moves while playing", speech.positionMs() > 150)
        speech.play(asset, "again")
        waitFor(10_000) { it is PlaybackState.Playing && it.requestId == "again" }
        assertTrue("Listen again starts from the beginning", speech.positionMs() < 400)
    }

    /** Leaving the app frees the player and its playback thread; the next Listen builds a new one (AUD-12, QLT-06). */
    @Test fun backgroundStopReleasesThePlayer() = runBlocking {
        fun playbackThreads() = Thread.getAllStackTraces().keys.count { it.isAlive && it.name.startsWith("ExoPlayer:Playback") }
        val before = playbackThreads()
        speech.play(clip(VoiceId.TYPECAST, "g01"), "first")
        waitFor(10_000) { it is PlaybackState.Playing }
        assertEquals("one player while listening", before + 1, playbackThreads())
        speech.stop(StopReason.BACKGROUND)
        assertEquals(PlaybackState.Idle, speech.state.value)
        withTimeout(5_000) { while (playbackThreads() > before) delay(50) }
        speech.play(clip(VoiceId.TYPECAST, "g01"), "after")
        waitFor(10_000) { it is PlaybackState.Playing && it.requestId == "after" }
        assertEquals("Listen works again on a new player", before + 1, playbackThreads())
    }

    @Test fun cancelWhileLoadingStaysSilent() = runBlocking { // AUD-08/09
        speech.play(clip(VoiceId.TYPECAST, "g01"), "cancelled")
        speech.stop(StopReason.USER)
        assertEquals(PlaybackState.Idle, speech.state.value)
        delay(1_500)
        assertEquals("no late start after Cancel", PlaybackState.Idle, speech.state.value)
    }
}
