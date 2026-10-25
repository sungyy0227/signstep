package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.fixtures.FakeSpeech
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.SequenceIds
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayKoreanTest {
    private val g05 = CardId("g05")
    private val typecast = AudioAssetRef(VoiceId.TYPECAST, g05, AssetId("typecast/g05.mp3"))

    /** Typecast has g05; Gemini does not. */
    private val catalog: CatalogPort = object : CatalogPort by FixtureCatalog() {
        override suspend fun availableAudio(voiceId: VoiceId, cardId: CardId) =
            if (voiceId == VoiceId.TYPECAST && cardId == g05) AudioAvailability.Available(typecast) else AudioAvailability.Missing
    }
    private val speech = FakeSpeech()
    private val play = PlayKorean(catalog, speech, SequenceIds("play"))

    @Test fun missingVoiceClipDoesNotBorrowOtherVoice() = runBlocking { // AUD-07, ER-08
        assertEquals(PlayKorean.Result.UNAVAILABLE, play(VoiceId.GEMINI, g05))
        assertTrue("nothing plays, not even the other voice", speech.played.isEmpty())
    }

    @Test fun everyListenIsANewRequestFromTheStart() = runBlocking { // AUD-08 replay
        assertEquals(PlayKorean.Result.STARTED, play(VoiceId.TYPECAST, g05))
        speech.ready()
        speech.end()
        assertEquals(PlayKorean.Result.STARTED, play(VoiceId.TYPECAST, g05))
        assertEquals(listOf(typecast to "play-1", typecast to "play-2"), speech.played)
        StopKorean(speech)(StopReason.USER)
        assertEquals(listOf(StopReason.USER), speech.stops)
    }
}
