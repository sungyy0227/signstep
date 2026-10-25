package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PreferenceWriteResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FakeSpeech
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** AUD-01~03, AUD-06: the voice choice, its order of steps and its preference write. */
class ChangeVoiceTest {
    private val store = FakePreferencesStore(AppPreferences(onboardingComplete = false))
    private val preferences = PreferencesCoordinator(store)
    private val speech = FakeSpeech()
    private val change = ChangeVoice(preferences, speech)

    private suspend fun shownVoice() = (preferences.observe().first() as PreferencesResult.Loaded).preferences.selectedVoiceId

    @Test fun defaultIsBooqoo() = runBlocking { // AUD-01
        assertEquals(VoiceId.TYPECAST, shownVoice())
        assertEquals("an unknown saved id starts with 부끄 too", VoiceId.TYPECAST, VoiceId.orDefault("bogus"))
        assertEquals(VoiceId.TYPECAST, VoiceId.orDefault(null))
    }

    @Test fun voiceSwitchStopsWithoutAutoplay() = runBlocking { // AUD-02
        speech.play(AudioAssetRef(VoiceId.TYPECAST, CardId("g01"), AssetId("typecast/g01.mp3")), "listen-1")
        speech.ready()
        assertEquals(VoiceChangeResult.Saved, change.execute(VoiceId.GEMINI))
        assertEquals(listOf(StopReason.VOICE_CHANGED), speech.stops)
        assertEquals("nothing new plays", 1, speech.played.size)
        assertEquals(VoiceId.GEMINI, store.snapshot.selectedVoiceId)
        assertEquals(VoiceId.GEMINI, shownVoice())
    }

    @Test fun sameVoiceAgainDoesNothing() = runBlocking { // AUD-03
        assertEquals(VoiceChangeResult.Unchanged, change.execute(VoiceId.TYPECAST))
        assertTrue(speech.stops.isEmpty())
        assertEquals(0, store.writes)
        change.execute(VoiceId.GEMINI)
        assertEquals(VoiceChangeResult.Unchanged, change.execute(VoiceId.GEMINI))
        assertEquals(1, store.writes)
    }

    @Test fun failedSaveKeepsTheChoiceAndRetrySaves() = runBlocking { // AUD-06, ER-10
        store.failNextWrite = StoreFailure.IO
        val failed = change.execute(VoiceId.GEMINI) as VoiceChangeResult.SaveFailed
        assertEquals(VoiceId.GEMINI, shownVoice())
        assertEquals("the saved row is untouched", VoiceId.TYPECAST, store.snapshot.selectedVoiceId)
        assertEquals(failed.generation, preferences.voiceSaveFailure.value)
        assertEquals(VoiceChangeResult.Saved, change.retryVoicePreference(failed.generation))
        assertEquals(VoiceId.GEMINI, store.snapshot.selectedVoiceId)
        assertEquals(null, preferences.voiceSaveFailure.value)
    }

    @Test fun oldVoiceRetryCannotOverwriteNewChoice() = runBlocking { // AUD-06
        store.failNextWrite = StoreFailure.IO
        val old = change.execute(VoiceId.GEMINI) as VoiceChangeResult.SaveFailed
        assertEquals(VoiceChangeResult.Saved, change.execute(VoiceId.TYPECAST))
        assertEquals(VoiceChangeResult.Superseded, change.retryVoicePreference(old.generation))
        assertEquals(VoiceId.TYPECAST, store.snapshot.selectedVoiceId)
        assertEquals(VoiceId.TYPECAST, shownVoice())
    }

    @Test fun fastSwitchesSaveTheLastChoice() = runBlocking { // AUD-06: 부끄→Kore→부끄 while a write is slow
        val gate = CompletableDeferred<Unit>()
        val slow = object : PreferencesStore by store {
            override suspend fun chooseVoice(id: VoiceId): PreferenceWriteResult {
                gate.await()
                return store.chooseVoice(id)
            }
        }
        val change = ChangeVoice(PreferencesCoordinator(slow), speech)
        val first = launch { change.execute(VoiceId.GEMINI) }
        yield()
        val second = launch { change.execute(VoiceId.TYPECAST) }
        yield()
        gate.complete(Unit)
        first.join(); second.join()
        assertEquals("the last choice is the saved one", VoiceId.TYPECAST, store.snapshot.selectedVoiceId)
    }

    @Test fun onboardingWriteDoesNotOverwriteVoice() = runBlocking { // AUD-06: each write only its own column
        store.failNextWrite = StoreFailure.IO
        change.execute(VoiceId.GEMINI)
        assertTrue(preferences.completeOnboarding() is PreferenceWriteResult.Saved)
        assertEquals(VoiceId.GEMINI, shownVoice())
        assertTrue((preferences.observe().first() as PreferencesResult.Loaded).preferences.onboardingComplete)
        assertEquals(VoiceChangeResult.Saved, change.retryVoicePreference(preferences.voiceSaveFailure.value!!))
        assertEquals(AppPreferences(onboardingComplete = true, selectedVoiceId = VoiceId.GEMINI), store.snapshot)
    }
}
