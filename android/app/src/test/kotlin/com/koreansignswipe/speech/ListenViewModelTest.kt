package com.koreansignswipe.speech

import com.koreansignswipe.domain.application.PlayKorean
import com.koreansignswipe.domain.application.StopKorean
import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FakeSpeech
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.ui.speech.ListenController
import com.koreansignswipe.ui.speech.ListenStatus
import com.koreansignswipe.ui.speech.ListenViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The shared Listen button: Listen → Cancel/Stop → Retry, the selected voice, no autoplay (AUD-07/08/10, ER-07). */
class ListenViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val coffee = CardId("g01")
    private val bibimbap = CardId("g06")

    /** Every card has a clip in both voices. */
    private val catalog: CatalogPort = object : CatalogPort by FixtureCatalog() {
        override suspend fun availableAudio(voiceId: VoiceId, cardId: CardId) =
            AudioAvailability.Available(AudioAssetRef(voiceId, cardId, AssetId("${voiceId.value}/${cardId.value}")))
    }
    private val speech = FakeSpeech()
    private val preferences = FakePreferencesStore(AppPreferences(onboardingComplete = true, selectedVoiceId = VoiceId.GEMINI))
    private val listen by lazy { ListenViewModel(speech, preferences, PlayKorean(catalog, speech, SequenceIds("play")), StopKorean(speech)) }

    private fun status(card: CardId = coffee, available: Boolean = true) = ListenController.status(listen.playback.value, card, available)

    @Test fun nothingPlaysUntilListenIsTapped() {
        assertTrue(speech.played.isEmpty())
        assertEquals(ListenStatus.IDLE, status())
        assertEquals(ListenStatus.UNAVAILABLE, status(available = false))
    }

    @Test fun listenUsesTheSelectedVoice() { // AUD-07: the chosen voice's own clip
        listen.tap(coffee)
        assertEquals(VoiceId.GEMINI, speech.played.single().first.voiceId)
        assertEquals(ListenStatus.LOADING, status())
        assertEquals("other cards stay Listen", ListenStatus.IDLE, status(bibimbap))
    }

    @Test fun cancelWhileLoadingAndStopWhilePlaying() { // AUD-08
        listen.tap(coffee)
        listen.tap(coffee) // Cancel
        assertEquals(listOf(StopReason.USER), speech.stops)
        assertEquals(ListenStatus.IDLE, status())

        listen.tap(coffee)
        speech.ready()
        assertEquals(ListenStatus.PLAYING, status())
        listen.tap(coffee) // Stop audio
        assertEquals(listOf(StopReason.USER, StopReason.USER), speech.stops)
        assertEquals(PlaybackState.Idle, listen.playback.value)
    }

    @Test fun listenAgainAndRetryStartNewRequests() { // AUD-08 replay, ER-07 retry
        listen.tap(coffee)
        speech.ready()
        speech.end()
        listen.tap(coffee) // Listen again after the end
        speech.fail()
        assertEquals(ListenStatus.FAILED, status())
        listen.tap(coffee) // Retry audio
        assertEquals(listOf("play-1", "play-2", "play-3"), speech.played.map { it.second })
        assertEquals(ListenStatus.LOADING, status())
    }

    @Test fun leavingStopsOnlyItsOwnClip() { // AUD-10 screen change
        listen.tap(coffee)
        speech.ready()
        listen.leave(bibimbap)
        assertTrue("another card's button leaving does not silence this one", speech.stops.isEmpty())
        listen.leave(coffee)
        assertEquals(listOf(StopReason.NAVIGATION), speech.stops)
        assertEquals(PlaybackState.Idle, listen.playback.value)
    }
}
