package com.koreansignswipe.ui.learning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.LocalizedExplanation
import com.koreansignswipe.domain.model.LocalizedLabels
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.Session
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * SC-04/DG-01/SC-05. Every screen state is derived from the saved learning state: a choice moves on
 * (or opens the answer) only after its commit, and a failed commit keeps the question with the
 * answer hidden. Commands go through the process-wide [LearningCoordinator] (Undo token, Retry).
 */
@HiltViewModel
class LearningViewModel @Inject constructor(
    private val store: LearningStore,
    private val catalog: CatalogPort,
    private val preferences: PreferencesStore,
    private val learning: LearningCoordinator,
    private val app: AppCoordinator,
) : ViewModel() {
    private data class Local(val saving: Boolean = false, val failure: LearningFailure? = null, val peeking: Boolean = false)

    /** Bundled content read once: cards, labels, explanations and which voice has which clip. */
    private class Content(
        val cards: Map<CardId, Card>,
        val labels: LocalizedLabels?,
        val explanations: Map<CardId, LocalizedExplanation>,
        val audio: Set<Pair<VoiceId, CardId>>,
    )

    private val locale = LearnerLocale(Locale.getDefault().toLanguageTag())
    private val local = MutableStateFlow(Local())
    private val content = flow {
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards.orEmpty().associateBy { it.id }
        val explanations = cards.keys.mapNotNull { id ->
            (catalog.readExplanation(id, locale) as? ExplanationResult.Found)?.explanation?.let { id to it }
        }.toMap()
        val audio = VoiceId.SUPPORTED.flatMap { voice ->
            cards.keys.filter { catalog.availableAudio(voice, it) is AudioAvailability.Available }.map { voice to it }
        }.toSet()
        emit(Content(cards, (catalog.readLabels(locale) as? LabelsResult.Found)?.labels, explanations, audio))
    }
    private val voice = preferences.observe().map { (it as? PreferencesResult.Loaded)?.preferences?.selectedVoiceId ?: VoiceId.DEFAULT }

    val uiState: StateFlow<LearningUiState> = combine(store.observe(), content, voice, local, ::build)
        .stateIn(viewModelScope, SharingStarted.Eagerly, LearningUiState.Loading)

    fun classify(status: LearningStatus) {
        val question = uiState.value as? LearningUiState.Question ?: return
        if (question.saving || question.failure != null) return
        val session = currentSession() ?: return
        val card = session.currentCardId ?: return
        submit(LearningFailure.CLASSIFY) { learning.submit(LearningCommand.Classify(session.id, card, status)) }
    }

    fun acknowledgeAnswer() {
        val pending = uiState.value as? LearningUiState.AnswerPending ?: return
        if (pending.saving || pending.failure != null) return
        val session = currentSession() ?: return
        submit(LearningFailure.ACKNOWLEDGE) { learning.submit(LearningCommand.AcknowledgeAnswer(session.id, pending.card.cardId)) }
    }

    /** A right swipe held past the threshold shows the current card's meaning; nothing is saved (FR-26). */
    fun peek(on: Boolean) {
        val question = uiState.value as? LearningUiState.Question
        if (on && (question == null || question.saving || question.failure != null)) return
        if (local.value.peeking != on) local.value = local.value.copy(peeking = on)
    }

    /** Re-sends the failed command's envelope unchanged. */
    fun retry() {
        val failure = local.value.failure ?: return
        if (local.value.saving) return
        submit(failure) { learning.retryFailed() }
    }

    /** Drops the failed command; the choice or confirmation stays unsaved. */
    fun cancelFailure() {
        learning.cancelFailure()
        local.value = Local()
    }

    fun close() {
        if (!local.value.saving) app.goHome()
    }

    /** Leaving the summary ends the Undo window (PRD 5.3). */
    fun finishSummary() {
        learning.expireUndo()
        app.goHome()
    }

    /** One command at a time: the screen stays locked until the store answers. */
    private fun submit(failure: LearningFailure, command: suspend () -> CommandResult?) {
        if (local.value.saving) return
        local.value = Local(saving = true)
        viewModelScope.launch {
            local.value = when (command()) {
                is CommandResult.Applied, is CommandResult.AlreadyApplied, is CommandResult.Rejected, is CommandResult.Conflict, null -> Local()
                is CommandResult.Failed, is CommandResult.Unavailable, is CommandResult.CatalogUnavailable -> Local(failure = failure)
            }
        }
    }

    /** The session the state on screen was built from; commands always name it explicitly. */
    private var latestSession: Session? = null

    private fun currentSession(): Session? = latestSession

    private fun build(read: ReadLearningResult, content: Content, voice: VoiceId, local: Local): LearningUiState {
        val state = (read as? ReadLearningResult.Loaded)?.learning?.state ?: return LearningUiState.ReadFailure
        val session = state.session ?: return LearningUiState.Empty.also { latestSession = null }
        latestSession = session
        val explanation = { id: CardId -> content.explanations[id] }
        val header = header(session, state, content.labels)
        fun deckCard(id: CardId) = content.cards[id]?.let {
            DeckCard(it.id, it.photoAssetId, content.labels?.locations?.get(it.locationId), isNew = it.id !in state.records)
        }
        val pending = state.pendingAnswer
        return when {
            pending != null -> {
                val card = deckCard(pending) ?: return LearningUiState.Empty
                val korean = content.cards[pending]?.koreanText.orEmpty()
                val explanation = explanation(pending)
                LearningUiState.AnswerPending(
                    header = header, card = card,
                    answer = Answer(korean, explanation?.meaning, explanation?.context),
                    speech = SpeechSlot(korean, (voice to pending) in content.audio),
                    isLast = session.lifecycle == SessionLifecycle.COMPLETED,
                    saving = local.saving, failure = local.failure,
                )
            }
            session.lifecycle == SessionLifecycle.COMPLETED && session.cardIds.isEmpty() -> LearningUiState.Empty
            session.lifecycle == SessionLifecycle.COMPLETED -> {
                val results = session.results.values
                LearningUiState.Summary(
                    header = header,
                    viewed = results.size,
                    known = results.count { it == LearningStatus.KNOWN },
                    review = results.count { it == LearningStatus.REVIEW },
                    skipped = session.exclusions.size,
                    toReview = session.cardIds.filter { session.results[it] == LearningStatus.REVIEW }
                        .map { ReviewItem(content.cards[it]?.koreanText.orEmpty(), explanation(it)?.meaning) },
                )
            }
            else -> {
                // The preview exists only while a valid right swipe is held, and never while saving or failed.
                val peeked = session.currentCardId?.takeIf { local.peeking && !local.saving && local.failure == null }
                LearningUiState.Question(
                    header = header,
                    deck = session.cardIds.drop(session.cursor).take(3).mapNotNull(::deckCard),
                    saving = local.saving, failure = local.failure,
                    peek = peeked?.let { id -> Answer(content.cards[id]?.koreanText.orEmpty(), explanation(id)?.meaning, explanation(id)?.context) },
                )
            }
        }
    }

    /** Sign `i` of `n`: while an answer is open it keeps the classified photo's number. */
    private fun header(session: Session, state: LearningState, labels: LocalizedLabels?): SessionHeader {
        val category = when (val origin = session.origin) {
            is SessionRequest.NewInCategory -> origin.categoryId
            is SessionRequest.Browse -> origin.categoryId
            is SessionRequest.Review -> null
        }
        val index = if (state.pendingAnswer != null || session.lifecycle == SessionLifecycle.COMPLETED) session.cursor else session.cursor + 1
        return SessionHeader(category?.let { labels?.categories?.get(it)?.name ?: it.value }, index, session.cardIds.size, session.cursor)
    }
}
