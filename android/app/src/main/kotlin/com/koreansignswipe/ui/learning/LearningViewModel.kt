package com.koreansignswipe.ui.learning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.platform.locale.learnerLocales
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.LocalizedExplanation
import com.koreansignswipe.domain.model.LocalizedLabels
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.Session
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.UndoToken
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.domain.policy.StreakPolicy
import com.koreansignswipe.domain.policy.CatalogSessionPolicy
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * SC-04/DG-01/SC-05/SC-09. Every screen state is derived from the saved learning state: a choice moves on
 * (or opens the answer) only after its commit, and a failed commit keeps the question with the
 * answer hidden. Commands go through the process-wide [LearningCoordinator] (Undo token, Retry).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LearningViewModel @Inject constructor(
    private val store: LearningStore,
    private val catalog: CatalogPort,
    private val preferences: PreferencesStore,
    private val learning: LearningCoordinator,
    private val app: AppCoordinator,
    private val clock: EpochClock,
    private val dates: LocalDateProvider,
    private val languages: AppLanguagePort,
) : ViewModel() {
    /**
     * Screen-only state. [knownCheck] is the card just saved as KNOWN by the button; [viewer] the card
     * whose full photo is open. Neither is saved.
     */
    private data class Local(
        val saving: Boolean = false,
        val failure: LearningFailure? = null,
        val peeking: Boolean = false,
        val knownCheck: CardId? = null,
        val viewer: CardId? = null,
    )

    /** Bundled content read once: cards, labels, explanations and which voice has which clip. */
    private class Content(
        val cards: Map<CardId, Card>,
        val labels: LocalizedLabels?,
        val explanations: Map<CardId, LocalizedExplanation>,
        val audio: Set<Pair<VoiceId, CardId>>,
        val fallback: Set<CardId>,
    )

    private val local = MutableStateFlow(Local())

    /** Photos that failed to load (ER-06) and a counter that makes Try again decode them anew. Not saved. */
    private data class Photos(val missing: Set<CardId> = emptySet(), val attempt: Int = 0)

    private val photos = MutableStateFlow(Photos())
    private var checkTimer: Job? = null
    /** Read again in the new language when it changes; a slower read in the old language is dropped (LOC-07). */
    private val contentAttempt = MutableStateFlow(0)
    private val content = combine(languages.learnerLocales(), contentAttempt) { locale, _ -> locale }.mapLatest { locale ->
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards.orEmpty().associateBy { it.id }
        learning.reconcileCatalog()
        val explanations = cards.keys.mapNotNull { id ->
            (catalog.readExplanation(id, locale) as? ExplanationResult.Found)?.explanation?.let { id to it }
        }.toMap()
        val audio = VoiceId.SUPPORTED.flatMap { voice ->
            cards.keys.filter { catalog.availableAudio(voice, it) is AudioAvailability.Available }.map { voice to it }
        }.toSet()
        Content(cards, (catalog.readLabels(locale) as? LabelsResult.Found)?.labels, explanations, audio,
            explanations.filterValues { it.languageTag.language != locale.language }.keys)
    }
    private val voice = preferences.observe().map { (it as? PreferencesResult.Loaded)?.preferences?.selectedVoiceId ?: VoiceId.DEFAULT }

    val uiState: StateFlow<LearningUiState> = combine(store.observe(), content, voice, combine(local, photos, ::Pair), learning.undoToken) {
        read, content, voice, (local, photos), token -> build(read, content, voice, local, photos, token)
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LearningUiState.Loading)

    /**
     * [viaButton] KNOWN gets the four-second meaning check (FR-26), except on the last photo, which
     * goes straight to the summary. A swipe never shows it: holding the swipe already showed the meaning.
     */
    fun classify(status: LearningStatus, viaButton: Boolean = false) {
        val question = uiState.value as? LearningUiState.Question ?: return
        if (question.saving || question.failure != null || question.viewer != null || question.photoUnavailable) return
        val session = currentSession() ?: return
        val card = session.currentCardId ?: return
        if (question.deck.firstOrNull()?.cardId != card) return
        submit(LearningFailure.CLASSIFY, settled = { result ->
            val stillActive = (result as? CommandResult.Applied)?.current?.state?.session?.lifecycle == SessionLifecycle.ACTIVE
            if (viaButton && status == LearningStatus.KNOWN && stillActive) showKnownCheck(card)
        }) { learning.submit(LearningCommand.Classify(session.id, card, status)) }
    }

    fun acknowledgeAnswer() {
        val pending = uiState.value as? LearningUiState.AnswerPending ?: return
        if (pending.saving || pending.failure != null || pending.answer.meaning.isNullOrBlank() || pending.answer.context.isNullOrBlank()) return
        val session = currentSession() ?: return
        submit(LearningFailure.ACKNOWLEDGE) { learning.submit(LearningCommand.AcknowledgeAnswer(session.id, pending.card.cardId)) }
    }

    /** The same command from the top bar, the answer and the summary (UND-01..05): one Undo per choice. */
    fun undo() {
        if (local.value.saving || learning.undoToken.value == null) return
        submit(LearningFailure.UNDO) { learning.undoLast() }
    }

    /** "I didn't know" on the check: the KNOWN choice becomes REVIEW in one commit and the answer opens. */
    fun correctToReview() {
        val card = local.value.knownCheck ?: return
        if (local.value.saving) return
        submit(LearningFailure.CORRECT) { learning.correctToReview(card) }
    }

    /** A right swipe held past the threshold shows the current card's meaning; nothing is saved (FR-26). */
    fun peek(on: Boolean) {
        val question = uiState.value as? LearningUiState.Question
        if (on && (question == null || question.saving || question.failure != null)) return
        if (local.value.peeking != on) local.value = local.value.copy(peeking = on)
    }

    /** SC-09 over the current photo. Closing returns to the same card; nothing is classified (GST-10). */
    fun openPhoto() {
        val question = uiState.value as? LearningUiState.Question ?: return
        val card = question.deck.firstOrNull()?.cardId ?: return
        if (!question.saving && !question.photoUnavailable) local.value = local.value.copy(viewer = card, peeking = false)
    }

    /** The photo could not be decoded: choices and zoom stop until Try again or Skip this sign (ER-06). */
    fun photoFailed(cardId: CardId) = photos.update { it.copy(missing = it.missing + cardId) }

    fun retryPhoto() {
        val card = (uiState.value as? LearningUiState.Question)?.deck?.firstOrNull()?.cardId ?: return
        photos.update { Photos(it.missing - card, it.attempt + 1) }
    }

    /** Takes the current card out of the session; no record or study is written (GST-11). */
    fun skipPhoto() {
        val question = uiState.value as? LearningUiState.Question ?: return
        if (!question.photoUnavailable || question.saving) return
        val session = currentSession() ?: return
        val card = session.currentCardId ?: return
        submit(LearningFailure.SKIP) { learning.submit(LearningCommand.SkipImage(session.id, card)) }
    }

    fun closePhoto() {
        local.value = local.value.copy(viewer = null)
    }

    /**
     * SC-05 "Review again": only this session's REVIEW cards that are still to review, unlike the home
     * Review (all of them). The finished session is replaced, so no DG-02 question is needed.
     */
    fun reviewAgain() {
        val summary = uiState.value as? LearningUiState.Summary ?: return
        if (summary.saving || summary.review == 0) return
        val session = currentSession() ?: return
        val ids = session.cardIds.filter { session.results[it] == LearningStatus.REVIEW }
        submit(LearningFailure.START) {
            learning.startSession(SessionRequest.Review(ReviewScope.Session(session.id, ids))).also { result ->
                (result as? CommandResult.Applied)?.current?.state?.session?.let { app.openLearning(it.id) }
            }
        }
    }

    /** Re-sends the failed command's envelope unchanged. */
    fun retry() {
        if (uiState.value is LearningUiState.ReadFailure) {
            contentAttempt.update { it + 1 }
            return
        }
        val pending = uiState.value as? LearningUiState.AnswerPending
        if (pending != null && !pending.saving && pending.failure == null && pending.answer.meaning == null) {
            contentAttempt.update { it + 1 }
            return
        }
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
        if (local.value.saving) return
        clearKnownCheck()
        local.value = Local()
        app.goHome()
    }

    /** Leaving the summary ends the Undo window (PRD 5.3). */
    fun finishSummary() {
        learning.expireUndo()
        local.value = Local()
        app.goHome()
    }

    private fun showKnownCheck(card: CardId) {
        local.value = local.value.copy(knownCheck = card)
        checkTimer = viewModelScope.launch {
            delay(KNOWN_CHECK_MS)
            if (local.value.knownCheck == card) local.value = local.value.copy(knownCheck = null)
        }
    }

    private fun clearKnownCheck() {
        checkTimer?.cancel()
        checkTimer = null
    }

    /** One command at a time: the screen stays locked until the store answers. A new command closes the check. */
    private fun submit(failure: LearningFailure, settled: (CommandResult?) -> Unit = {}, command: suspend () -> CommandResult?) {
        if (local.value.saving) return
        clearKnownCheck()
        local.value = Local(saving = true)
        viewModelScope.launch {
            val result = command()
            local.value = when (result) {
                is CommandResult.Applied, is CommandResult.AlreadyApplied, is CommandResult.Rejected, is CommandResult.Conflict, null -> Local()
                is CommandResult.Failed, is CommandResult.Unavailable, is CommandResult.CatalogUnavailable -> Local(failure = failure)
            }
            settled(result)
        }
    }

    /** The session the state on screen was built from; commands always name it explicitly. */
    private var latestSession: Session? = null

    private fun currentSession(): Session? = latestSession

    private fun build(read: ReadLearningResult, content: Content, voice: VoiceId, local: Local, photos: Photos, token: UndoToken?): LearningUiState {
        val state = (read as? ReadLearningResult.Loaded)?.learning?.state ?: return LearningUiState.ReadFailure
        // A failed repair must never display a later photo while commands still target an obsolete id.
        if (CatalogSessionPolicy.reconcile(state, content.cards.keys) != state) return LearningUiState.ReadFailure
        val session = state.session ?: return LearningUiState.Empty.also { latestSession = null }
        latestSession = session
        val canUndo = token?.sessionId == session.id && !local.saving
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
                    answer = Answer(korean, explanation?.meaning, explanation?.context, pending in content.fallback),
                    speech = SpeechSlot(korean, (voice to pending) in content.audio),
                    isLast = session.lifecycle == SessionLifecycle.COMPLETED,
                    saving = local.saving, failure = local.failure, canUndo = canUndo,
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
                    canUndo = canUndo, saving = local.saving, failure = local.failure,
                    streak = StreakPolicy.summarize(state.studyDays, dates.dateOf(clock.nowMs()).toLocalDate()),
                )
            }
            else -> {
                // The preview exists only while a valid right swipe is held, and never while saving or failed.
                val peeked = session.currentCardId?.takeIf { local.peeking && !local.saving && local.failure == null }
                val checked = local.knownCheck?.takeIf { session.results[it] == LearningStatus.KNOWN }
                LearningUiState.Question(
                    header = header,
                    deck = session.cardIds.drop(session.cursor).take(3).mapNotNull(::deckCard),
                    saving = local.saving, failure = local.failure,
                    peek = peeked?.let { id -> Answer(content.cards[id]?.koreanText.orEmpty(), explanation(id)?.meaning, explanation(id)?.context, id in content.fallback) },
                    canUndo = canUndo,
                    knownCheck = checked?.let { KnownCheck(content.cards[it]?.koreanText.orEmpty(), explanation(it)?.meaning) },
                    viewer = local.viewer?.let { id -> content.cards[id]?.let { PhotoView(id, it.photoAssetId) } },
                    photoUnavailable = session.currentCardId in photos.missing,
                    photoAttempt = photos.attempt,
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

    private companion object {
        const val KNOWN_CHECK_MS = 4_000L
    }
}
