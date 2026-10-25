package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.PreferenceWriteResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.PreferencesStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The process's one way to the preferences (AUD-06). Writes run one at a time, so 부끄→Kore→부끄 saves the
 * last choice. The voice chosen in this process is shown everywhere even while its save has failed; a save
 * or Retry of an older choice ([select] generation) is dropped. Each write touches only its own column, so
 * onboarding, voice and quiz grading never overwrite each other.
 */
class PreferencesCoordinator(private val store: PreferencesStore) : PreferencesStore {
    private val lock = Mutex()
    private val chosen = MutableStateFlow<VoiceId?>(null)
    private val failed = MutableStateFlow<Long?>(null)
    private var generation = 0L

    /** The generation of the voice choice whose save failed, for the non-blocking notice and its Retry. */
    val voiceSaveFailure: StateFlow<Long?> = failed.asStateFlow()

    override fun observe(): Flow<PreferencesResult> = combine(store.observe(), chosen) { result, voice ->
        if (voice != null && result is PreferencesResult.Loaded) PreferencesResult.Loaded(result.preferences.copy(selectedVoiceId = voice))
        else result
    }

    /** Uses [id] from now on and returns its generation, or null when it already is the choice (AUD-03). */
    suspend fun select(id: VoiceId): Long? {
        val current = chosen.value ?: (store.observe().first() as? PreferencesResult.Loaded)?.preferences?.selectedVoiceId ?: VoiceId.DEFAULT
        if (current == id) return null
        generation++
        chosen.value = id
        failed.value = null
        return generation
    }

    /** Saves the choice of [generation]; null when a newer choice has replaced it. */
    suspend fun saveVoice(generation: Long): PreferenceWriteResult? = lock.withLock {
        val voice = chosen.value
        if (generation != this.generation || voice == null) return@withLock null
        store.chooseVoice(voice).also { failed.value = if (it is PreferenceWriteResult.Failed) generation else null }
    }

    /** Retry only for the failed save of the current choice. */
    suspend fun retryVoice(generation: Long): PreferenceWriteResult? =
        if (failed.value == generation) saveVoice(generation) else null

    /** The port's plain write, for callers that do not need the stop of [ChangeVoice]; the same rules apply. */
    override suspend fun chooseVoice(id: VoiceId): PreferenceWriteResult {
        val write = select(id)?.let { saveVoice(it) }
        // Already the choice, or a newer one replaced it: no second write.
        return write ?: (observe().first() as? PreferencesResult.Loaded)?.let { PreferenceWriteResult.Saved(it.preferences) }
            ?: lock.withLock { store.chooseVoice(id) }
    }

    override suspend fun completeOnboarding(): PreferenceWriteResult = lock.withLock { store.completeOnboarding() }

    override suspend fun chooseQuizGrading(grading: QuizGrading): PreferenceWriteResult = lock.withLock { store.chooseQuizGrading(grading) }
}
