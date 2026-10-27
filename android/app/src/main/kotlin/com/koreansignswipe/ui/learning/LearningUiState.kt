package com.koreansignswipe.ui.learning

import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.StreakSummary
import com.koreansignswipe.domain.policy.StreakPolicy

/** Top bar of SC-04/SC-05. [categoryName] is null for a review session. */
data class SessionHeader(val categoryName: String?, val index: Int, val total: Int, val done: Int)

/** A photo in the deck. Deliberately has no meaning or context: nothing here can reveal the answer. [isNew] = never classified. */
data class DeckCard(val cardId: CardId, val photo: AssetId, val location: String?, val isNew: Boolean = false)

/** What DG-01 reveals, only after the REVIEW choice is saved. [meaning] is null when no explanation could be read. */
data class Answer(val korean: String, val meaning: String?, val context: String?, val isFallback: Boolean = false)

enum class LearningFailure { CLASSIFY, ACKNOWLEDGE, UNDO, CORRECT, START, SKIP }

/** The meaning shown for four seconds after the "I know it" button, with a way to change the answer (FR-26). */
data class KnownCheck(val korean: String, val meaning: String?)

/** SC-09: the full photo of [cardId] over the screen that opened it. */
data class PhotoView(val cardId: CardId, val photo: AssetId)

/** The Korean text the answer's Listen reads, and whether the selected voice has its clip. */
data class SpeechSlot(val korean: String, val available: Boolean)

data class ReviewItem(val korean: String, val meaning: String?)

/**
 * SC-04, DG-01 and SC-05 derived from the saved learning state only. The answer sheet is driven by
 * `pendingAnswer`, never by a separate cursor; a pending answer wins over the summary.
 */
sealed interface LearningUiState {
    data object Loading : LearningUiState

    data object ReadFailure : LearningUiState

    /** No session, or every photo in it was skipped (EM-05). */
    data object Empty : LearningUiState

    /**
     * [deck] is the current card followed by at most two real next cards. [peek] is the current card's
     * meaning, present only while a right swipe is held past the threshold (FR-26); nothing is saved.
     */
    data class Question(
        val header: SessionHeader,
        val deck: List<DeckCard>,
        val saving: Boolean = false,
        val failure: LearningFailure? = null,
        val peek: Answer? = null,
        val canUndo: Boolean = false,
        val knownCheck: KnownCheck? = null,
        val viewer: PhotoView? = null,
        /** The front photo failed to load: only Try again or Skip this sign (ER-06). */
        val photoUnavailable: Boolean = false,
        val photoAttempt: Int = 0,
    ) : LearningUiState

    data class AnswerPending(
        val header: SessionHeader,
        val card: DeckCard,
        val answer: Answer,
        val speech: SpeechSlot,
        val isLast: Boolean,
        val saving: Boolean = false,
        val failure: LearningFailure? = null,
        val canUndo: Boolean = false,
    ) : LearningUiState

    data class Summary(
        val header: SessionHeader,
        val viewed: Int,
        val known: Int,
        val review: Int,
        val skipped: Int,
        val toReview: List<ReviewItem>,
        val canUndo: Boolean = false,
        val saving: Boolean = false,
        val failure: LearningFailure? = null,
        /** Today's streak, goal and week after this session (AC-27). */
        val streak: StreakSummary = StreakSummary(0, 0, 0, StreakPolicy.DAILY_GOAL, emptyList()),
    ) : LearningUiState
}
