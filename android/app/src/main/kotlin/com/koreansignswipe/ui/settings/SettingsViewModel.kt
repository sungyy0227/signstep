package com.koreansignswipe.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.ui.components.AppTab
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loading: Boolean = true,
    val readFailure: Boolean = false,
    /** Something to clear: records or a session, or learning that cannot be read (the way out of ER-05). */
    val canReset: Boolean = false,
    val confirmReset: Boolean = false,
    val busy: Boolean = false,
    val resetFailed: Boolean = false,
    val resetDone: Boolean = false,
    val grading: QuizGrading = QuizGrading.INSTANT,
)

/**
 * SC-08 learning part: How swiping works, Reset learning progress behind DG-03, and the note that progress
 * stays on this device. Reset clears learning only; the guide flag and the voice stay (UND-10).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    store: LearningStore,
    private val learning: LearningCoordinator,
    private val app: AppCoordinator,
    private val preferences: PreferencesStore,
) : ViewModel() {
    private data class Local(val confirm: Boolean = false, val busy: Boolean = false, val failed: Boolean = false, val done: Boolean = false)

    private val local = MutableStateFlow(Local())

    private val grading = preferences.observe().map { (it as? PreferencesResult.Loaded)?.preferences?.quizGrading ?: QuizGrading.INSTANT }

    val uiState: StateFlow<SettingsUiState> = combine(store.observe(), local, grading) { read, local, grading ->
        val state = (read as? ReadLearningResult.Loaded)?.learning?.state
        SettingsUiState(
            loading = false,
            readFailure = state == null,
            canReset = state == null || state.records.isNotEmpty() || state.session != null,
            confirmReset = local.confirm,
            busy = local.busy,
            resetFailed = local.failed,
            resetDone = local.done,
            grading = grading,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    fun requestReset() {
        if (uiState.value.canReset && !local.value.busy) local.update { it.copy(confirm = true, done = false) }
    }

    fun cancelReset() = local.update { it.copy(confirm = false) }

    fun confirmReset() = run { learning.reset() }

    /** Re-sends a failed Reset command as-is; an unreadable reset is simply tried again. */
    fun retryReset() = run { learning.retryFailed() ?: learning.reset() }

    fun cancelFailure() {
        learning.cancelFailure()
        local.update { it.copy(failed = false) }
    }

    fun howSwipingWorks() = app.replayOnboarding()

    /** MCQ-12: a preference, so Reset keeps it. A failed write keeps the current choice. */
    fun chooseGrading(grading: QuizGrading) {
        viewModelScope.launch { preferences.chooseQuizGrading(grading) }
    }

    fun openTab(tab: AppTab) = app.openTab(tab)

    private fun run(command: suspend () -> CommandResult) {
        if (local.value.busy) return
        local.value = Local(busy = true)
        viewModelScope.launch {
            local.value = when (command()) {
                is CommandResult.Applied, is CommandResult.AlreadyApplied -> Local(done = true)
                else -> Local(failed = true)
            }
        }
    }
}
