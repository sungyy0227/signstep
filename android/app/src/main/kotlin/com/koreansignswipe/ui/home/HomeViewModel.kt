package com.koreansignswipe.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.platform.locale.learnerLocales
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.domain.application.ObserveReviewAvailability
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.Category
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.LocalizedLabels
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.domain.model.StreakSummary
import com.koreansignswipe.domain.policy.StreakPolicy
import com.koreansignswipe.domain.policy.CatalogSessionPolicy
import com.koreansignswipe.ui.components.AppTab
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CategoryTile(
    val id: CategoryId,
    val name: String,
    val photo: AssetId,
    val total: Int,
    val learned: Int,
    val ready: Int,
)

/** [categoryName] is null for a review session. */
/** The session Continue learning resumes; [nextPhoto] is the sign it opens on. */
data class ActiveSession(val sessionId: SessionId, val categoryName: String?, val done: Int, val total: Int, val nextPhoto: AssetId? = null)

data class HomeUiState(
    val loading: Boolean = true,
    val readFailure: Boolean = false,
    val learned: Int = 0,
    val toReview: Int = 0,
    val fresh: Int = 0,
    val categories: List<CategoryTile> = emptyList(),
    val active: ActiveSession? = null,
    val replacePrompt: Boolean = false,
    val emptyCategory: CategoryId? = null,
    val busy: Boolean = false,
    val startFailed: Boolean = false,
    val confirmReset: Boolean = false,
    val resetFailed: Boolean = false,
    /** Review was tapped with no words to review: an empty state explains it instead of a disabled tile. */
    val reviewEmpty: Boolean = false,
    val streak: StreakSummary = StreakSummary(0, 0, 0, StreakPolicy.DAILY_GOAL, emptyList()),
)

/**
 * SC-02 and DG-02. Counts come from the saved records only. A start is saved first and the
 * learning screen opens only after that commit; an active session is never replaced without the
 * learner's explicit "Start new session".
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val store: LearningStore,
    private val catalog: CatalogPort,
    private val clock: EpochClock,
    private val learning: LearningCoordinator,
    private val app: AppCoordinator,
    private val dates: LocalDateProvider,
    languages: AppLanguagePort,
    activity: com.koreansignswipe.domain.port.StudyActivityPort = com.koreansignswipe.domain.port.LearningStudyActivity(store),
    private val missionPrivacy: com.koreansignswipe.domain.port.MissionPrivacyPort = com.koreansignswipe.domain.port.NoMissionPrivacy,
) : ViewModel() {
    private data class Local(
        val prompt: SessionRequest? = null,
        val lastRequest: SessionRequest? = null,
        val emptyCategory: CategoryId? = null,
        val busy: Boolean = false,
        val startFailed: Boolean = false,
        val confirmReset: Boolean = false,
        val resetFailed: Boolean = false,
        val reviewEmpty: Boolean = false,
    )

    private class Content(val categories: List<Category>, val cards: List<Card>, val labels: LocalizedLabels?)

    private val local = MutableStateFlow(Local())
    private val reads = MutableStateFlow(0)
    /** Bumped when time alone changes the ready counts: at the next due time and on resume. */
    private val ticks = MutableStateFlow(0)
    private val saved = reads.flatMapLatest { store.observe() }
    private val content = combine(languages.learnerLocales(), reads) { locale, _ -> locale }.mapLatest { locale ->
        val cards = catalog.readCards() as? CatalogResult.Loaded
        if (cards != null) learning.reconcileCatalog()
        val labels = catalog.readLabels(locale) as? LabelsResult.Found
        cards?.let { Content(it.catalog.categories, it.catalog.cards, labels?.labels) }
    }

    val uiState: StateFlow<HomeUiState> = combine(saved, content, local, ticks, activity.observeDays()) { read, content, local, _, days -> build(read, content, local, days) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    init {
        // Waits for the earliest review time still ahead, then recounts; a new save restarts the wait.
        viewModelScope.launch {
            saved.collectLatest { read ->
                val records = (read as? ReadLearningResult.Loaded)?.learning?.state?.records?.values ?: return@collectLatest
                while (true) {
                    val now = clock.nowMs()
                    val next = ObserveReviewAvailability.nextDueAfter(records, now) ?: break
                    delay(next - now)
                    ticks.update { it + 1 }
                }
            }
        }
    }

    fun start(categoryId: CategoryId) {
        val state = uiState.value
        if (state.readFailure || state.busy || state.loading) return
        val request = SessionRequest.NewInCategory(categoryId)
        if (state.active != null) local.update { it.copy(prompt = request, emptyCategory = null) }
        else run(request, replaceActive = false)
    }

    fun continueSession() {
        val active = uiState.value.active ?: return
        local.update { it.copy(prompt = null) }
        app.openLearning(active.sessionId)
    }

    fun confirmReplace() {
        val request = local.value.prompt ?: return
        run(request, replaceActive = true)
    }

    fun cancelReplace() = local.update { it.copy(prompt = null) }

    /**
     * Re-sends the failed envelope unchanged. Without one (e.g. after a conflict) the request runs
     * again as a plain start, so an active session still goes through the DG-02 choice.
     */
    fun retryStart() {
        if (local.value.busy) return
        local.update { it.copy(busy = true, startFailed = false) }
        viewModelScope.launch {
            val request = local.value.lastRequest
            val result = learning.retryFailed()
            when {
                result != null -> handle(result, request)
                request != null -> {
                    local.update { it.copy(busy = false) }
                    run(request, replaceActive = false)
                }
                else -> local.update { it.copy(busy = false) }
            }
        }
    }

    fun dismissStartError() {
        learning.cancelFailure()
        local.update { it.copy(startFailed = false) }
    }

    fun retryRead() {
        viewModelScope.launch {
            app.resolve()
            reads.update { it + 1 }
        }
    }

    fun openSettings() = app.openSettings()
    /** SC-10 from the streak card. */
    fun openStreak() = app.openStreak()

    /** SC-11. */
    fun openMissions() = app.openMissions()

    /** SC-18. */
    fun openInterpret() = app.openInterpret()
    fun openQuiz() = app.openQuiz()
    /** DG-04 → DG-03: while learning cannot be read, the learner may choose to reset it (ER-05). */
    fun requestReset() = local.update { it.copy(confirmReset = true, resetFailed = false) }

    fun cancelReset() = local.update { it.copy(confirmReset = false) }

    fun confirmReset() {
        if (local.value.busy) return
        local.update { it.copy(busy = true, resetFailed = false) }
        viewModelScope.launch {
            val ok = learning.reset().let { it is CommandResult.Applied || it is CommandResult.AlreadyApplied }
            if (ok) { missionPrivacy.clear(); app.resolve() }
            local.update { it.copy(busy = false, confirmReset = false, resetFailed = !ok) }
        }
    }
    fun openTab(tab: AppTab) = app.openTab(tab)
    /** On resume: the device may have slept past a due time. */
    fun refresh() = ticks.update { it + 1 }

    /** Every card currently to review, before its date too (SC-02 Review). */
    fun dismissReviewEmpty() = local.update { it.copy(reviewEmpty = false) }

    /** From the empty review state: the quiz works with any words, so it is the next useful step. */
    fun quizFromReviewEmpty() {
        dismissReviewEmpty()
        openQuiz()
    }

    fun startReview() {
        val state = uiState.value
        if (state.readFailure || state.busy || state.loading) return
        if (state.toReview == 0) {
            local.update { it.copy(reviewEmpty = true) }
            return
        }
        val request = SessionRequest.Review(ReviewScope.All)
        if (state.active != null) local.update { it.copy(prompt = request, emptyCategory = null) }
        else run(request, replaceActive = false)
    }

    /** SC-03 on [categoryId]. */
    fun browse(categoryId: CategoryId?) = app.openBrowse(categoryId)

    private fun run(request: SessionRequest, replaceActive: Boolean) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, startFailed = false, emptyCategory = null, lastRequest = request) }
        viewModelScope.launch { handle(learning.startSession(request, replaceActive), request) }
    }

    private fun handle(result: CommandResult, request: SessionRequest?) {
        val session = when (result) {
            is CommandResult.Applied -> result.current.state.session
            is CommandResult.AlreadyApplied -> result.current.state.session
            else -> null
        }
        val category = (request as? SessionRequest.NewInCategory)?.categoryId
        when {
            session != null -> {
                local.value = Local()
                app.openLearning(session.id)
            }
            result is CommandResult.Rejected && result.reason == RejectionReason.NO_AVAILABLE_CARDS ->
                local.update { it.copy(busy = false, prompt = null, emptyCategory = category) }
            result is CommandResult.Rejected && result.reason == RejectionReason.ACTIVE_SESSION_EXISTS ->
                local.update { it.copy(busy = false, prompt = request) }
            else -> local.update { it.copy(busy = false, prompt = null, startFailed = true) }
        }
    }

    private fun build(read: ReadLearningResult, content: Content?, local: Local, days: Map<com.koreansignswipe.domain.model.LocalDateKey, Int>?): HomeUiState {
        if (content == null) return HomeUiState(loading = true)
        val name = { id: CategoryId -> content.labels?.categories?.get(id)?.name ?: id.value }
        val state = (read as? ReadLearningResult.Loaded)?.learning?.state
        val needsRepair = state != null && CatalogSessionPolicy.reconcile(state, content.cards.mapTo(HashSet()) { it.id }) != state
        val records = state?.records.orEmpty()
        val now = clock.nowMs()
        val status = { card: Card -> records[card.id]?.status }
        val tiles = content.categories.map { category ->
            val cards = content.cards.filter { it.categoryId == category.id }
            CategoryTile(
                id = category.id, name = name(category.id), photo = category.photoAssetId, total = cards.size,
                learned = cards.count { status(it) == LearningStatus.KNOWN },
                ready = cards.count { records[it.id]?.isDueAt(now) ?: true },
            )
        }
        val known = content.cards.count { status(it) == LearningStatus.KNOWN }
        val review = content.cards.count { status(it) == LearningStatus.REVIEW }
        return HomeUiState(
            loading = false,
            readFailure = state == null || days == null || needsRepair,
            learned = known,
            toReview = review,
            fresh = content.cards.size - known - review,
            categories = tiles,
            active = state?.takeUnless { needsRepair }?.let { active(it, name) { id -> content.cards.firstOrNull { it.id == id }?.photoAssetId } },
            replacePrompt = local.prompt != null,
            emptyCategory = local.emptyCategory,
            busy = local.busy,
            startFailed = local.startFailed,
            streak = StreakPolicy.summarize(days.orEmpty(), dates.dateOf(now).toLocalDate()),
            confirmReset = local.confirmReset,
            resetFailed = local.resetFailed,
            reviewEmpty = local.reviewEmpty,
        )
    }

    private fun active(state: LearningState, name: (CategoryId) -> String, photo: (CardId) -> AssetId?): ActiveSession? {
        val session = state.session?.takeIf { it.lifecycle == SessionLifecycle.ACTIVE } ?: return null
        val category = when (val origin = session.origin) {
            is SessionRequest.NewInCategory -> origin.categoryId
            is SessionRequest.Browse -> origin.categoryId
            is SessionRequest.Review -> null
        }
        return ActiveSession(session.id, category?.let(name), session.cursor, session.cardIds.size, session.cardIds.getOrNull(session.cursor)?.let(photo))
    }
}
