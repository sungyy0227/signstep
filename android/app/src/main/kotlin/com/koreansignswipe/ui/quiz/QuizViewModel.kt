package com.koreansignswipe.ui.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.platform.locale.learnerLocales
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LocalizedLabels
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.QuizBank
import com.koreansignswipe.domain.model.QuizBankResult
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.QuizItemType
import com.koreansignswipe.domain.model.QuizMode
import com.koreansignswipe.domain.model.QuizPlan
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.policy.QuizGrader
import com.koreansignswipe.domain.policy.QuizSelectionPolicy
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.domain.port.QuizBankPort
import com.koreansignswipe.ui.learning.ReviewItem
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class QuizStage { START, QUESTION, RESULT }

/** How an option looks: picked (Check first), right answer, the wrong pick, or the other options after answering. */
enum class OptionLook { PLAIN, PICKED, CORRECT, WRONG, DIM }

data class ModeCount(val mode: QuizMode, val count: Int)

data class CategoryCount(val id: CategoryId, val name: String, val count: Int)

/** SC-11: the chosen mode (and deck), what each could ask, and how many questions this quiz will have (at most 10). */
data class QuizStartState(
    val mode: QuizMode = QuizMode.RANDOM,
    val category: CategoryId? = null,
    val modes: List<ModeCount> = emptyList(),
    val categories: List<CategoryCount> = emptyList(),
    val available: Int = 0,
    val length: Int = 0,
    val grading: QuizGrading = QuizGrading.INSTANT,
) {
    val canStart: Boolean get() = length > 0
}

data class QuizOptionView(val korean: String, val look: OptionLook)

/** The answer shown after a pick, with the Listen of its Korean word in the selected voice. */
data class QuizFeedback(val cardId: CardId, val korean: String, val meaning: String?, val audioAvailable: Boolean = false)

/** SC-12. [answered] once the answer is saved; [canCheck] when Check first has a pick to submit. */
data class QuizQuestionState(
    val index: Int,
    val total: Int,
    val answeredCount: Int,
    val type: QuizItemType,
    val prompt: String,
    val options: List<QuizOptionView>,
    val answered: Boolean,
    val correct: Boolean?,
    val feedback: QuizFeedback?,
    val grading: QuizGrading,
    val canCheck: Boolean,
    val isLast: Boolean,
    val saving: Boolean = false,
    val failed: Boolean = false,
)

/** SC-13: this quiz's accuracy only; memory levels changed separately with each answer. */
data class QuizResultState(val correct: Int, val total: Int, val rate: Int, val wrong: List<ReviewItem>)

data class QuizUiState(
    val stage: QuizStage = QuizStage.START,
    val loading: Boolean = true,
    /** The bundled clues could not be read; no quiz can start. */
    val unavailable: Boolean = false,
    val readFailure: Boolean = false,
    val start: QuizStartState = QuizStartState(),
    val question: QuizQuestionState? = null,
    val result: QuizResultState? = null,
    val leavePrompt: Boolean = false,
    val replacePrompt: Boolean = false,
    val startFailed: Boolean = false,
)

/**
 * SC-11..13 (SRS 5.6). The quiz itself lives only in memory; each answer is saved the moment it is
 * submitted (on the tap, or on Check answer) as one AnswerQuiz command, which ends the swipe Undo. There
 * is no Undo in a quiz, and leaving keeps the answers already given (MCQ-10).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QuizViewModel(
    store: LearningStore,
    private val catalog: CatalogPort,
    private val bank: QuizBankPort,
    private val preferences: PreferencesStore,
    private val learning: LearningCoordinator,
    private val app: AppCoordinator,
    private val random: Random,
    languages: AppLanguagePort,
) : ViewModel() {
    @Inject constructor(
        store: LearningStore,
        catalog: CatalogPort,
        bank: QuizBankPort,
        preferences: PreferencesStore,
        learning: LearningCoordinator,
        app: AppCoordinator,
        languages: AppLanguagePort,
    ) : this(store, catalog, bank, preferences, learning, app, Random.Default, languages)

    private class Content(val cards: List<Card>, val labels: LocalizedLabels?, val meanings: Map<CardId, String>, val bank: QuizBank?)

    private data class Given(val choice: Int, val correct: Boolean)

    private data class Run(val plan: QuizPlan, val answers: List<Given> = emptyList(), val index: Int = 0, val picked: Int? = null) {
        val question get() = plan.questions[index]
        val answeredCurrent: Boolean get() = answers.size > index
        val finished: Boolean get() = index >= plan.questions.size
    }

    private data class Local(
        val stage: QuizStage = QuizStage.START,
        val mode: QuizMode = QuizMode.RANDOM,
        val category: CategoryId? = null,
        val run: Run? = null,
        val saving: Boolean = false,
        /** The choice whose save failed; Retry re-sends the same command. */
        val failedChoice: Int? = null,
        val leavePrompt: Boolean = false,
        val replace: SessionRequest? = null,
        val startFailed: Boolean = false,
    )

    private val local = MutableStateFlow(Local())
    private var content: Content? = null
    private var records: Map<CardId, LearningRecord> = emptyMap()
    private var activeSession: SessionId? = null

    private val loaded = languages.learnerLocales().mapLatest { locale ->
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards.orEmpty()
        val meanings = cards.mapNotNull { card ->
            (catalog.readExplanation(card.id, locale) as? ExplanationResult.Found)?.explanation?.meaning?.let { card.id to it }
        }.toMap()
        val labels = (catalog.readLabels(locale) as? LabelsResult.Found)?.labels
        Content(cards, labels, meanings, (bank.readBank(locale) as? QuizBankResult.Loaded)?.bank)
    }

    /** Which voice has which clip; checked apart from the content so the quiz never waits for the audio files. */
    private val audio = flow {
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards.orEmpty()
        emit(VoiceId.SUPPORTED.flatMap { voice ->
            cards.filter { catalog.availableAudio(voice, it.id) is AudioAvailability.Available }.map { voice to it.id }
        }.toSet())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    private val chosen = preferences.observe().map {
        val preferences = (it as? PreferencesResult.Loaded)?.preferences
        (preferences?.quizGrading ?: QuizGrading.INSTANT) to (preferences?.selectedVoiceId ?: VoiceId.DEFAULT)
    }

    val uiState: StateFlow<QuizUiState> = combine(store.observe(), loaded, chosen, audio, local) { read, content, (grading, voice), audio, local ->
        build(read, content, grading, audio.filter { it.first == voice }.mapTo(HashSet()) { it.second }, local)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, QuizUiState())

    /** Entering SC-11 again after a finished or left quiz starts from the setup; a running quiz is kept. */
    fun open() = local.update { if (it.run == null || it.stage == QuizStage.RESULT) Local(mode = it.mode, category = it.category) else it.copy(leavePrompt = false) }

    fun setMode(mode: QuizMode) = local.update { if (it.stage == QuizStage.START) it.copy(mode = mode) else it }

    fun setCategory(id: CategoryId) = local.update { if (it.stage == QuizStage.START) it.copy(category = id) else it }

    fun start() {
        val state = uiState.value
        val content = content ?: return
        val bank = content.bank ?: return
        if (state.stage != QuizStage.START || !state.start.canStart || state.readFailure) return
        val plan = QuizSelectionPolicy.build(state.start.mode, state.start.category, content.cards, records, bank, content.meanings, random)
        if (plan.questions.isEmpty()) return
        local.update { it.copy(stage = QuizStage.QUESTION, run = Run(plan), leavePrompt = false) }
    }

    /** INSTANT saves on the tap; CHECK only marks the pick, which can still change (MCQ-12). */
    fun pick(choice: Int) {
        val run = local.value.run ?: return
        if (local.value.stage != QuizStage.QUESTION || run.answeredCurrent || local.value.saving || local.value.failedChoice != null) return
        if (choice !in run.question.optionIds.indices) return
        if (uiState.value.question?.grading == QuizGrading.CHECK) local.update { it.copy(run = run.copy(picked = choice)) } else submit(choice)
    }

    fun check() {
        val picked = local.value.run?.picked ?: return
        submit(picked)
    }

    fun retry() {
        val choice = local.value.failedChoice ?: return
        if (local.value.saving) return
        local.update { it.copy(saving = true) }
        viewModelScope.launch { settle(choice, learning.retryFailed()) }
    }

    fun cancelFailure() {
        learning.cancelFailure()
        local.update { it.copy(failedChoice = null) }
    }

    fun next() {
        val run = local.value.run ?: return
        if (!run.answeredCurrent || local.value.saving) return
        val moved = run.copy(index = run.index + 1, picked = null)
        local.update { it.copy(run = moved, stage = if (moved.finished) QuizStage.RESULT else QuizStage.QUESTION) }
    }

    /** With answers given, leaving asks first; nothing is ever un-saved. */
    fun leave() {
        val state = local.value
        val run = state.run
        if (state.stage == QuizStage.QUESTION && run != null && run.answers.isNotEmpty() && !run.finished) {
            local.update { it.copy(leavePrompt = true) }
        } else {
            goHome()
        }
    }

    fun confirmLeave() = goHome()

    fun cancelLeave() = local.update { it.copy(leavePrompt = false) }

    fun playAgain() = local.update { Local(mode = it.mode, category = it.category) }

    /** SC-13 Review wrong words: a review session of the missed cards that are still to review. */
    fun reviewWrong() {
        val run = local.value.run ?: return
        val wrong = run.plan.questions.zip(run.answers).filter { !it.second.correct }.map { it.first.cardId }
        if (wrong.isEmpty()) return
        startReview(SessionRequest.Review(ReviewScope.Session(QUIZ_SESSION, wrong)), replaceActive = false)
    }

    fun confirmReplace() {
        val request = local.value.replace ?: return
        startReview(request, replaceActive = true)
    }

    fun continueSession() {
        local.update { it.copy(replace = null) }
        activeSession?.let(app::openLearning)
    }

    fun cancelReplace() = local.update { it.copy(replace = null) }

    private fun startReview(request: SessionRequest, replaceActive: Boolean) {
        if (local.value.saving) return
        local.update { it.copy(saving = true, startFailed = false) }
        viewModelScope.launch {
            val result = learning.startSession(request, replaceActive)
            val session = (result as? CommandResult.Applied)?.current?.state?.session ?: (result as? CommandResult.AlreadyApplied)?.current?.state?.session
            when {
                session != null -> {
                    local.value = Local(mode = local.value.mode, category = local.value.category)
                    app.openLearning(session.id)
                }
                result is CommandResult.Rejected && result.reason == RejectionReason.ACTIVE_SESSION_EXISTS ->
                    local.update { it.copy(saving = false, replace = request) }
                else -> local.update { it.copy(saving = false, replace = null, startFailed = true) }
            }
        }
    }

    private fun submit(choice: Int) {
        val run = local.value.run ?: return
        if (run.answeredCurrent || local.value.saving) return
        val question = run.question
        val chosen = QuizGrader.chosen(question, choice) ?: return
        local.update { it.copy(saving = true) }
        viewModelScope.launch { settle(choice, learning.submit(LearningCommand.AnswerQuiz(question.cardId, chosen, question.itemId))) }
    }

    private fun settle(choice: Int, result: CommandResult?) {
        val run = local.value.run ?: return
        local.value = when (result) {
            is CommandResult.Applied, is CommandResult.AlreadyApplied -> local.value.copy(saving = false, failedChoice = null,
                run = run.copy(answers = run.answers + Given(choice, QuizGrader.isCorrect(run.question, choice)), picked = choice))
            else -> local.value.copy(saving = false, failedChoice = choice)
        }
    }

    private fun goHome() {
        local.update { Local(mode = it.mode, category = it.category) }
        app.goHome()
    }

    private fun build(read: ReadLearningResult, content: Content, grading: QuizGrading, clips: Set<CardId>, local: Local): QuizUiState {
        this.content = content
        val state = (read as? ReadLearningResult.Loaded)?.learning?.state
        records = state?.records.orEmpty()
        activeSession = state?.session?.takeIf { it.lifecycle == SessionLifecycle.ACTIVE }?.id
        val bank = content.bank
        val category = local.category ?: content.labels?.let { content.cards.firstOrNull()?.categoryId } ?: content.cards.firstOrNull()?.categoryId
        fun count(mode: QuizMode, cat: CategoryId?) =
            if (bank == null || state == null) 0 else QuizSelectionPolicy.candidates(mode, cat, content.cards, records, bank, content.meanings).size
        val categoryIds = content.cards.map { it.categoryId }.distinct()
        val available = count(local.mode, category)
        val start = QuizStartState(
            mode = local.mode,
            category = category,
            modes = QuizMode.entries.map { ModeCount(it, count(it, category)) },
            categories = categoryIds.map { CategoryCount(it, content.labels?.categories?.get(it)?.name ?: it.value, count(QuizMode.CATEGORY, it)) },
            available = available,
            length = minOf(QuizSelectionPolicy.DEFAULT_LENGTH, available),
            grading = grading,
        )
        val run = local.run
        val question = run?.takeIf { local.stage == QuizStage.QUESTION && !it.finished }?.let { r ->
            val q = r.question
            val given = r.answers.getOrNull(r.index)
            val korean = content.cards.associate { it.id to it.koreanText }
            QuizQuestionState(
                index = r.index, total = r.plan.questions.size, answeredCount = r.answers.size, type = q.type, prompt = bank?.items?.firstOrNull { it.id == q.itemId && it.cardId == q.cardId && it.type == q.type }?.prompt ?: q.prompt,
                options = q.optionIds.mapIndexed { i, id ->
                    QuizOptionView(korean[id].orEmpty(), when {
                        given == null -> if (r.picked == i && grading == QuizGrading.CHECK) OptionLook.PICKED else OptionLook.PLAIN
                        i == q.answerIndex -> OptionLook.CORRECT
                        i == given.choice -> OptionLook.WRONG
                        else -> OptionLook.DIM
                    })
                },
                answered = given != null, correct = given?.correct,
                feedback = given?.let { QuizFeedback(q.cardId, korean[q.cardId].orEmpty(), content.meanings[q.cardId], q.cardId in clips) },
                grading = grading, canCheck = given == null && r.picked != null && grading == QuizGrading.CHECK,
                isLast = r.index + 1 == r.plan.questions.size, saving = local.saving, failed = local.failedChoice != null,
            )
        }
        val result = run?.takeIf { local.stage == QuizStage.RESULT }?.let { r ->
            val correct = r.answers.count { it.correct }
            QuizResultState(correct, r.answers.size, if (r.answers.isEmpty()) 0 else (correct * 100.0 / r.answers.size).roundToInt(),
                r.plan.questions.zip(r.answers).filter { !it.second.correct }.map { (q, _) ->
                    ReviewItem(content.cards.firstOrNull { it.id == q.cardId }?.koreanText.orEmpty(), content.meanings[q.cardId])
                })
        }
        return QuizUiState(
            stage = local.stage, loading = false, unavailable = bank == null, readFailure = state == null,
            start = start, question = question, result = result, leavePrompt = local.leavePrompt,
            replacePrompt = local.replace != null, startFailed = local.startFailed,
        )
    }

    private companion object {
        /** Review wrong words is a review of the quiz's missed cards; the quiz has no saved session of its own. */
        val QUIZ_SESSION = SessionId("quiz")
    }
}
