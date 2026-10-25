package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.PreferenceWriteResult
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.KoreanSpeechPort

sealed interface VoiceChangeResult {
    /** The voice was already the choice: nothing stops, nothing is written (AUD-03). */
    data object Unchanged : VoiceChangeResult
    data object Saved : VoiceChangeResult
    /** The choice is used in this process; [generation] is what Retry must name. */
    data class SaveFailed(val generation: Long, val reason: StoreFailure) : VoiceChangeResult
    /** A newer choice was made, so this one is no longer saved or retried. */
    data object Superseded : VoiceChangeResult
}

/**
 * SC-08 Korean voice: a new generation, then the old clip stops, the new voice applies, and the preference
 * is saved. Nothing plays by itself afterwards (AUD-02). A failed save keeps the choice for this process.
 */
class ChangeVoice(private val preferences: PreferencesCoordinator, private val speech: KoreanSpeechPort) {
    suspend fun execute(id: VoiceId): VoiceChangeResult {
        val generation = preferences.select(id) ?: return VoiceChangeResult.Unchanged
        speech.stop(StopReason.VOICE_CHANGED)
        return result(generation, preferences.saveVoice(generation))
    }

    suspend fun retryVoicePreference(generation: Long): VoiceChangeResult = result(generation, preferences.retryVoice(generation))

    private fun result(generation: Long, write: PreferenceWriteResult?): VoiceChangeResult = when (write) {
        null -> VoiceChangeResult.Superseded
        is PreferenceWriteResult.Saved -> VoiceChangeResult.Saved
        is PreferenceWriteResult.Failed -> VoiceChangeResult.SaveFailed(generation, write.reason)
    }
}
