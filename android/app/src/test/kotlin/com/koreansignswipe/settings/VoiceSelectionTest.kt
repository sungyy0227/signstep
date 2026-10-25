package com.koreansignswipe.settings

import com.koreansignswipe.domain.application.ChangeVoice
import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.application.PlayKorean
import com.koreansignswipe.domain.application.PreferencesCoordinator
import com.koreansignswipe.domain.application.StopKorean
import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FakeSpeech
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import com.koreansignswipe.ui.settings.SettingsViewModel
import com.koreansignswipe.ui.settings.VoiceSample
import com.koreansignswipe.ui.speech.ListenController
import com.koreansignswipe.ui.speech.ListenStatus
import com.koreansignswipe.ui.speech.ListenViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** SC-08 Korean voice (AUD-02~04, AUD-06, ER-10): choice, sample, and the same voice in every Listen. */
class VoiceSelectionTest {
    @get:Rule val main = MainDispatcherRule()

    private val coffee = CardId("g01")
    private var geminiMissing = emptySet<CardId>()
    private val catalog: CatalogPort = object : CatalogPort by FixtureCatalog() {
        override suspend fun availableAudio(voiceId: VoiceId, cardId: CardId) =
            if (voiceId == VoiceId.GEMINI && cardId in geminiMissing) AudioAvailability.Missing
            else AudioAvailability.Available(AudioAssetRef(voiceId, cardId, AssetId("${voiceId.value}/${cardId.value}")))
    }
    private val store = InMemoryLearningStore()
    private val saved = FakePreferencesStore(AppPreferences(onboardingComplete = true))
    private val preferences = PreferencesCoordinator(saved)
    private val speech = FakeSpeech()
    private val learning = LearningCoordinator(ExecuteLearningCommand(store, catalog, FixedClock(1_000L), SequenceIds()))
    private val settings by lazy {
        SettingsViewModel(store, learning, AppCoordinator(store, preferences), preferences, catalog, ChangeVoice(preferences, speech), FakeAppLanguagePort())
    }
    private val listen by lazy { ListenViewModel(speech, preferences, PlayKorean(catalog, speech, SequenceIds("play")), StopKorean(speech)) }
    private val ui get() = settings.uiState.value

    @Test fun defaultIsBooqooWithCoffeeSample() { // AUD-01, FR-21
        assertEquals(VoiceId.TYPECAST, ui.voice)
        assertEquals(VoiceSample(coffee, "커피", available = true), ui.sample)
        assertEquals(ui.total, ui.covered)
    }

    @Test fun sampleUsesCoffeeInSelectedVoice() { // AUD-04
        settings.chooseVoice(VoiceId.GEMINI)
        assertEquals(VoiceId.GEMINI, ui.voice)
        assertEquals(coffee, ui.sample?.cardId)
        listen.tap(coffee)
        assertEquals(AudioAssetRef(VoiceId.GEMINI, coffee, AssetId("gemini/g01")), speech.played.single().first)
    }

    @Test fun voiceSwitchStopsWithoutAutoplay() { // AUD-02
        listen.tap(coffee)
        speech.ready()
        settings.chooseVoice(VoiceId.GEMINI)
        assertEquals(listOf(StopReason.VOICE_CHANGED), speech.stops)
        assertEquals("the new voice does not start by itself", 1, speech.played.size)
        assertEquals(ListenStatus.IDLE, ListenController.status(listen.playback.value, coffee, available = true))
        assertEquals(VoiceId.GEMINI, saved.snapshot.selectedVoiceId)
    }

    @Test fun sameVoiceAgainKeepsPlaying() { // AUD-03
        listen.tap(coffee)
        speech.ready()
        settings.chooseVoice(VoiceId.TYPECAST)
        assertTrue(speech.stops.isEmpty())
        assertEquals(0, saved.writes)
    }

    @Test fun failedSaveKeepsChoiceWithRetry() { // AUD-06, ER-10
        saved.failNextWrite = StoreFailure.IO
        settings.chooseVoice(VoiceId.GEMINI)
        assertTrue(ui.voiceSaveFailed)
        assertEquals("the choice is still used", VoiceId.GEMINI, ui.voice)
        assertEquals(VoiceId.GEMINI, listen.voice.value)
        settings.retryVoice()
        assertFalse(ui.voiceSaveFailed)
        assertEquals(VoiceId.GEMINI, saved.snapshot.selectedVoiceId)
    }

    @Test fun partialVoiceShowsCoverageAndFirstAvailableSample() { // SRS 5.x partial bundle
        geminiMissing = setOf(coffee)
        settings.chooseVoice(VoiceId.GEMINI)
        assertEquals(FixtureCards.all.size - 1, ui.covered)
        assertEquals(FixtureCards.all.size, ui.total)
        assertEquals(VoiceSample(CardId("g02"), "빵집", available = true), ui.sample)
    }
}
