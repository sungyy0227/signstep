package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.PreferenceWriteResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.PreferencesStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Stateful preferences fake; each write changes only its own field. */
class FakePreferencesStore(initial: AppPreferences = AppPreferences.DEFAULT) : PreferencesStore {
    private val published = MutableStateFlow<PreferencesResult>(PreferencesResult.Loaded(initial))
    private var current = initial

    /** Next write fails (once) and changes nothing. */
    var failNextWrite: StoreFailure? = null

    /** Reads report this failure while set. */
    var unreadable: StoreFailure? = null
        set(value) {
            field = value
            published.value = value?.let { PreferencesResult.Unavailable(it) } ?: PreferencesResult.Loaded(current)
        }

    var writes: Int = 0
        private set

    val snapshot: AppPreferences get() = current

    override fun observe(): Flow<PreferencesResult> = published

    override suspend fun completeOnboarding(): PreferenceWriteResult = write { it.copy(onboardingComplete = true) }

    override suspend fun chooseVoice(id: VoiceId): PreferenceWriteResult = write { it.copy(selectedVoiceId = id) }

    override suspend fun chooseQuizGrading(grading: QuizGrading): PreferenceWriteResult = write { it.copy(quizGrading = grading) }

    private fun write(update: (AppPreferences) -> AppPreferences): PreferenceWriteResult {
        failNextWrite?.let { failNextWrite = null; return PreferenceWriteResult.Failed(it) }
        current = update(current)
        writes++
        published.value = PreferencesResult.Loaded(current)
        return PreferenceWriteResult.Saved(current)
    }
}
