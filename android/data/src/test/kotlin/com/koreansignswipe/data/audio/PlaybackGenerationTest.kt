package com.koreansignswipe.data.audio

import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PlaybackFailure
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.VoiceId
import org.junit.Assert.assertEquals
import org.junit.Test

/** AUD-08/09/12 at the state level: only the newest request may change what the screen shows. */
class PlaybackGenerationTest {
    private val g01 = AudioAssetRef(VoiceId.TYPECAST, CardId("g01"), AssetId("typecast/g01.mp3"))
    private val g02 = AudioAssetRef(VoiceId.GEMINI, CardId("g02"), AssetId("gemini/g02.wav"))

    @Test fun playReadyEndReturnsToIdle() {
        val machine = PlaybackGeneration()
        machine.start(g01, "a")
        assertEquals(PlaybackState.Loading(VoiceId.TYPECAST, CardId("g01"), "a"), machine.state)
        machine.ready("a")
        assertEquals(PlaybackState.Playing(VoiceId.TYPECAST, CardId("g01"), "a"), machine.state)
        machine.ended("a")
        assertEquals(PlaybackState.Idle, machine.state)
    }

    @Test fun cancelLoadingInvalidatesCallback() { // AUD-08
        val machine = PlaybackGeneration()
        machine.start(g01, "a")
        machine.stop()
        machine.ready("a")
        assertEquals("a late ready after Cancel plays nothing", PlaybackState.Idle, machine.state)
        machine.failed("a", PlaybackFailure.DECODE)
        assertEquals(PlaybackState.Idle, machine.state)
    }

    @Test fun newerRequestWins() { // AUD-09, AUD-12
        val machine = PlaybackGeneration()
        machine.start(g01, "a")
        machine.start(g02, "b")
        machine.ready("a")
        machine.ended("a")
        assertEquals(PlaybackState.Loading(VoiceId.GEMINI, CardId("g02"), "b"), machine.state)
        machine.failed("b", PlaybackFailure.IO)
        assertEquals(PlaybackState.Failed(VoiceId.GEMINI, CardId("g02"), "b", PlaybackFailure.IO), machine.state)
        assertEquals("the failed request can be retried with a new one", true, machine.isCurrent("b"))
    }
}
