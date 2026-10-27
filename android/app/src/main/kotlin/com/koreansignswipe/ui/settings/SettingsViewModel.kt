package com.koreansignswipe.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.application.ChangeVoice
import com.koreansignswipe.domain.application.PreferencesCoordinator
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.ui.components.AppTab
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.AppLanguageState
import com.koreansignswipe.platform.locale.LanguageChoice
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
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
    val voice: VoiceId = VoiceId.DEFAULT,
    val sample: VoiceSample? = null,
    val covered: Int = 0,
    val total: Int = 0,
    val voiceSaveFailed: Boolean = false,
)

/** FR-21: the first card the selected voice can read (커피 in both bundled voices). */
data class VoiceSample(val cardId: CardId, val korean: String, val available: Boolean)

/**
 * SC-08: Korean voice (부끄 · Typecast / Kore · Gemini, the coffee sample in the chosen voice and a Retry if
 * the choice could not be saved), Quiz grading, How swiping works, Reset learning progress behind DG-03 and
 * the note that progress stays on this device. Reset clears learning only; the guide flag and the voice stay (UND-10).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    store: LearningStore,
    private val learning: LearningCoordinator,
    private val app: AppCoordinator,
    private val preferences: PreferencesCoordinator,
    catalog: CatalogPort,
    private val changeVoice: ChangeVoice,
    private val languages: AppLanguagePort,
    activity: com.koreansignswipe.domain.port.StudyActivityPort = com.koreansignswipe.domain.port.LearningStudyActivity(store),
    private val missionPrivacy: com.koreansignswipe.domain.port.MissionPrivacyPort = com.koreansignswipe.domain.port.NoMissionPrivacy,
) : ViewModel() {
    private data class Local(val confirm: Boolean = false, val busy: Boolean = false, val failed: Boolean = false, val done: Boolean = false)

    private val local = MutableStateFlow(Local())

    private val chosen = preferences.observe().map {
        val loaded = (it as? PreferencesResult.Loaded)?.preferences
        (loaded?.quizGrading ?: QuizGrading.INSTANT) to (loaded?.selectedVoiceId ?: VoiceId.DEFAULT)
    }

    /** The cards in catalog order and which voice has which clip, read once. */
    private val clips = flow {
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards.orEmpty()
        emit(cards to VoiceId.SUPPORTED.flatMap { voice ->
            cards.filter { catalog.availableAudio(voice, it.id) is AudioAvailability.Available }.map { voice to it.id }
        }.toSet())
    }

    val uiState: StateFlow<SettingsUiState> = combine(combine(store.observe(), activity.observeDays()) { read, days -> read to days }, local, chosen, clips, preferences.voiceSaveFailure) {
            (read, days), local, (grading, voice), (cards, audio), saveFailure ->
        val state = (read as? ReadLearningResult.Loaded)?.learning?.state
        val voiced = cards.filter { (voice to it.id) in audio }
        SettingsUiState(
            loading = false,
            readFailure = state == null,
            canReset = state == null || state.records.isNotEmpty() || state.session != null || !days.isNullOrEmpty(),
            confirmReset = local.confirm,
            busy = local.busy,
            resetFailed = local.failed,
            resetDone = local.done,
            grading = grading,
            voice = voice,
            sample = voiced.firstOrNull()?.let { VoiceSample(it.id, it.koreanText, available = true) },
            covered = voiced.size,
            total = cards.size,
            voiceSaveFailed = saveFailure != null,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    /** Settings › Language: the platform keeps the choice; learning, voice and grading are untouched (FR-24). */
    val language: StateFlow<AppLanguageState> = languages.state

    fun chooseLanguage(choice: LanguageChoice) {
        languages.choose(choice)
    }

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

    /** AUD-02/03: the old clip stops, nothing new plays; the same voice again does nothing. */
    fun chooseVoice(id: VoiceId) {
        viewModelScope.launch { changeVoice.execute(id) }
    }

    /** ER-10: saves the current choice again; an older choice's Retry is ignored by [ChangeVoice]. */
    fun retryVoice() {
        val generation = preferences.voiceSaveFailure.value ?: return
        viewModelScope.launch { changeVoice.retryVoicePreference(generation) }
    }

    fun openTab(tab: AppTab) = app.openTab(tab)

    private fun run(command: suspend () -> CommandResult) {
        if (local.value.busy) return
        local.value = Local(busy = true)
        viewModelScope.launch {
            local.value = when (command()) {
                is CommandResult.Applied, is CommandResult.AlreadyApplied -> { missionPrivacy.clear(); Local(done = true) }
                else -> Local(failed = true)
            }
        }
    }
}
