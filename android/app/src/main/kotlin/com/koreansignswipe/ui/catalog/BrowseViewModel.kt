package com.koreansignswipe.ui.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.platform.locale.learnerLocales
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.Category
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.LocalizedLabels
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.policy.SelectionPolicy
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WordStatus { KNOWN, REVIEW, NEW }

/** A Korean word of a set and its status dot. Deliberately no meaning: the list must not give answers away. */
data class WordCell(val cardId: CardId, val korean: String, val status: WordStatus)

data class BrowseSet(val index: Int, val words: List<WordCell>)

data class CategoryChip(val id: CategoryId, val name: String)

data class BrowseUiState(
    val loading: Boolean = true,
    val readFailure: Boolean = false,
    val categories: List<CategoryChip> = emptyList(),
    val selected: CategoryId? = null,
    val sets: List<BrowseSet> = emptyList(),
    val replacePrompt: Boolean = false,
    val busy: Boolean = false,
    val startFailed: Boolean = false,
)

/**
 * SC-03 All signs. Each category is cut into fixed sets of 10 in ID order (the same cut as
 * [SelectionPolicy]); any set can be studied freely, known cards and cards before their date
 * included (SEL-10). Starting goes through the same DG-02 question as home when a session is active.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BrowseViewModel @Inject constructor(
    private val store: LearningStore,
    private val catalog: CatalogPort,
    private val learning: LearningCoordinator,
    private val app: AppCoordinator,
    languages: AppLanguagePort,
) : ViewModel() {
    private data class Local(
        val selected: CategoryId? = null,
        val prompt: SessionRequest? = null,
        val busy: Boolean = false,
        val startFailed: Boolean = false,
    )

    private class Content(val categories: List<Category>, val cards: List<Card>, val labels: LocalizedLabels?)

    private val local = MutableStateFlow(Local())
    private val content = languages.learnerLocales().mapLatest { locale ->
        val cards = catalog.readCards() as? CatalogResult.Loaded
        val labels = catalog.readLabels(locale) as? LabelsResult.Found
        cards?.let { Content(it.catalog.categories, it.catalog.cards, labels?.labels) }
    }

    val uiState: StateFlow<BrowseUiState> = combine(store.observe(), content, local, ::build)
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrowseUiState())

    /** Called each time the screen opens; a null category keeps the last one (or the first). */
    fun open(categoryId: CategoryId?) = local.update { Local(selected = categoryId ?: it.selected) }

    fun select(categoryId: CategoryId) = local.update { it.copy(selected = categoryId) }

    fun startSet(index: Int) {
        val state = uiState.value
        val category = state.selected ?: return
        if (state.readFailure || state.busy || state.loading || index !in state.sets.indices) return
        // An active session is refused by the store as ACTIVE_SESSION_EXISTS, which opens the DG-02 question.
        run(SessionRequest.Browse(category, index), replaceActive = false)
    }

    fun confirmReplace() {
        val request = local.value.prompt ?: return
        run(request, replaceActive = true)
    }

    fun cancelReplace() = local.update { it.copy(prompt = null) }

    /** DG-02 "Continue": back to the session that is already running. */
    fun continueSession() {
        local.update { it.copy(prompt = null) }
        activeSession?.let { app.openLearning(it) }
    }

    /** The running session the screen was last built from. */
    private var activeSession: SessionId? = null

    fun retryStart() {
        if (local.value.busy) return
        local.update { it.copy(busy = true, startFailed = false) }
        viewModelScope.launch {
            val result = learning.retryFailed()
            if (result == null) local.update { it.copy(busy = false) } else handle(result, null)
        }
    }

    fun dismissStartError() {
        learning.cancelFailure()
        local.update { it.copy(startFailed = false) }
    }

    fun back() = app.goHome()

    private fun run(request: SessionRequest, replaceActive: Boolean) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, startFailed = false) }
        viewModelScope.launch { handle(learning.startSession(request, replaceActive), request) }
    }

    private fun handle(result: CommandResult, request: SessionRequest?) {
        val session = when (result) {
            is CommandResult.Applied -> result.current.state.session
            is CommandResult.AlreadyApplied -> result.current.state.session
            else -> null
        }
        when {
            session != null -> {
                local.update { it.copy(prompt = null, busy = false) }
                app.openLearning(session.id)
            }
            result is CommandResult.Rejected && result.reason == RejectionReason.ACTIVE_SESSION_EXISTS ->
                local.update { it.copy(busy = false, prompt = request) }
            else -> local.update { it.copy(busy = false, prompt = null, startFailed = true) }
        }
    }

    private fun build(read: ReadLearningResult, content: Content?, local: Local): BrowseUiState {
        if (content == null) return BrowseUiState(loading = true)
        val state = (read as? ReadLearningResult.Loaded)?.learning?.state
        activeSession = state?.session?.takeIf { it.lifecycle == SessionLifecycle.ACTIVE }?.id
        val records = state?.records.orEmpty()
        val selected = local.selected?.takeIf { id -> content.categories.any { it.id == id } } ?: content.categories.firstOrNull()?.id
        val sets = content.cards.filter { it.categoryId == selected }.sortedBy { it.id.value }.chunked(SelectionPolicy.SET_SIZE)
            .mapIndexed { index, cards ->
                BrowseSet(index, cards.map { card ->
                    val status = when (records[card.id]?.status) {
                        LearningStatus.KNOWN -> WordStatus.KNOWN
                        LearningStatus.REVIEW -> WordStatus.REVIEW
                        null -> WordStatus.NEW
                    }
                    WordCell(card.id, card.koreanText, status)
                })
            }
        return BrowseUiState(
            loading = false,
            readFailure = state == null,
            categories = content.categories.map { CategoryChip(it.id, content.labels?.categories?.get(it.id)?.name ?: it.id.value) },
            selected = selected,
            sets = sets,
            replacePrompt = local.prompt != null,
            busy = local.busy,
            startFailed = local.startFailed,
        )
    }
}
