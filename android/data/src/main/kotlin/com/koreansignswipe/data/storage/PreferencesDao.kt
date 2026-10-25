package com.koreansignswipe.data.storage

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Each write changes only its own column, so onboarding and voice writes never overwrite each other. */
@Dao
interface PreferencesDao {
    @Query("SELECT * FROM app_preferences WHERE singletonId = 1")
    suspend fun read(): PreferencesEntity?

    @Query("SELECT * FROM app_preferences WHERE singletonId = 1")
    fun observe(): Flow<PreferencesEntity?>

    @Query("INSERT OR IGNORE INTO app_preferences (singletonId, onboardingComplete, selectedVoiceId, preferencesRevision, quizGrading) VALUES (1, 0, :defaultVoiceId, 0, 'INSTANT')")
    suspend fun ensureRow(defaultVoiceId: String)

    @Query("UPDATE app_preferences SET onboardingComplete = 1, preferencesRevision = preferencesRevision + 1 WHERE singletonId = 1")
    suspend fun completeOnboarding()

    @Query("UPDATE app_preferences SET selectedVoiceId = :voiceId, preferencesRevision = preferencesRevision + 1 WHERE singletonId = 1")
    suspend fun chooseVoice(voiceId: String)

    @Query("UPDATE app_preferences SET quizGrading = :grading, preferencesRevision = preferencesRevision + 1 WHERE singletonId = 1")
    suspend fun chooseQuizGrading(grading: String)
}
