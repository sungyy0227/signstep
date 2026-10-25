package com.koreansignswipe.domain.model

/** Kept apart from learning data; Reset never clears it. The app language is owned by the platform. */
data class AppPreferences(
    val onboardingComplete: Boolean = false,
    val selectedVoiceId: VoiceId = VoiceId.DEFAULT,
    val quizGrading: QuizGrading = QuizGrading.INSTANT,
) {
    companion object {
        val DEFAULT = AppPreferences()
    }
}

sealed interface PreferencesResult {
    data class Loaded(val preferences: AppPreferences) : PreferencesResult
    data class Unavailable(val reason: StoreFailure) : PreferencesResult
}

sealed interface PreferenceWriteResult {
    data class Saved(val preferences: AppPreferences) : PreferenceWriteResult
    data class Failed(val reason: StoreFailure) : PreferenceWriteResult
}
