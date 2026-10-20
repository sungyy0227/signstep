package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.PreferenceWriteResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.VoiceId
import kotlinx.coroutines.flow.Flow

/** Each write updates only its own column, so onboarding and voice never overwrite each other. */
interface PreferencesStore {
    fun observe(): Flow<PreferencesResult>
    suspend fun completeOnboarding(): PreferenceWriteResult
    suspend fun chooseVoice(id: VoiceId): PreferenceWriteResult
}
