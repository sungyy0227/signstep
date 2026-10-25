package com.koreansignswipe.data.storage

import androidx.room.withTransaction
import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.PreferenceWriteResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.PreferencesStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Separate from learning data; each write updates only its own column. An unknown voice id reads as the default. */
class RoomPreferencesStore(
    private val database: SignSwipeDatabase,
    private val dao: PreferencesDao = database.preferencesDao(),
) : PreferencesStore {
    override fun observe(): Flow<PreferencesResult> = dao.observe()
        .map<PreferencesEntity?, PreferencesResult> { PreferencesResult.Loaded(it.toPreferences()) }
        .catch { error -> emit(PreferencesResult.Unavailable(storeFailureOf(error))) }
        .distinctUntilChanged()

    override suspend fun completeOnboarding(): PreferenceWriteResult = write { dao.completeOnboarding() }

    override suspend fun chooseVoice(id: VoiceId): PreferenceWriteResult = write { dao.chooseVoice(id.value) }

    override suspend fun chooseQuizGrading(grading: QuizGrading): PreferenceWriteResult = write { dao.chooseQuizGrading(grading.name) }

    private suspend fun write(update: suspend () -> Unit): PreferenceWriteResult = protect(PreferenceWriteResult::Failed) {
        database.withTransaction {
            dao.ensureRow(VoiceId.DEFAULT.value)
            update()
            PreferenceWriteResult.Saved(dao.read().toPreferences())
        }
    }

    private fun PreferencesEntity?.toPreferences(): AppPreferences =
        if (this == null) AppPreferences.DEFAULT
        else AppPreferences(onboardingComplete, VoiceId.orDefault(selectedVoiceId),
            QuizGrading.entries.firstOrNull { it.name == quizGrading } ?: QuizGrading.INSTANT)
}
