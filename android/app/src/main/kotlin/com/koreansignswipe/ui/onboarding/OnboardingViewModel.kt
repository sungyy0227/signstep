package com.koreansignswipe.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.PreferenceWriteResult
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.ui.navigation.AppCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(val busy: Boolean = false, val saveFailed: Boolean = false)

/** First run moves to home only after completion is saved; a replay saves nothing (SC-01, UI-01). */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val preferences: PreferencesStore,
    private val app: AppCoordinator,
) : ViewModel() {
    private val state = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = state.asStateFlow()

    fun done(replay: Boolean) {
        if (replay) {
            app.finishReplay()
            return
        }
        if (state.value.busy) return
        state.value = OnboardingUiState(busy = true)
        viewModelScope.launch {
            when (preferences.completeOnboarding()) {
                is PreferenceWriteResult.Saved -> {
                    state.value = OnboardingUiState()
                    app.completeOnboarding()
                }
                is PreferenceWriteResult.Failed -> state.value = OnboardingUiState(saveFailed = true)
            }
        }
    }

    fun dismissError() = state.update { it.copy(saveFailed = false) }
}
