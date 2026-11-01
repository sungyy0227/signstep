package com.koreansignswipe.domain.model

/** Every change to persistent learning data. Screens put the session/card they acted on into the command. */
sealed interface LearningCommand {
    /**
     * [cardIds] is the selection frozen when the command was created, so a Retry never re-selects.
     * Replacing an ACTIVE session requires the learner's explicit [replaceActive] choice (DG-02).
     */
    data class StartSession(
        val request: SessionRequest,
        val cardIds: List<CardId>,
        val replaceActive: Boolean = false,
    ) : LearningCommand

    data class Classify(val sessionId: SessionId, val cardId: CardId, val status: LearningStatus) : LearningCommand

    data class AcknowledgeAnswer(val sessionId: SessionId, val cardId: CardId) : LearningCommand

    data class Undo(val token: UndoToken) : LearningCommand

    /**
     * "I didn't know" right after the "I know it" button (FR-26): goes back to [token]'s state and
     * classifies the same card as REVIEW in one transition, so the KNOWN answer is never counted.
     */
    data class CorrectKnownToReview(val token: UndoToken, val cardId: CardId) : LearningCommand

    /**
     * One submitted four-choice answer (SRS 5.6): the card's level, counts, history and study day follow the
     * QUIZ rules of the memory policy. It does not touch the swipe session and has no Undo.
     */
    data class AnswerQuiz(val cardId: CardId, val chosenId: CardId, val itemId: String) : LearningCommand

    data class SkipImage(val sessionId: SessionId, val cardId: CardId) : LearningCommand

    /** Frozen current catalog ids for an upgrade repair; records and study history remain intact. */
    data class ReconcileCatalog(val availableCardIds: Set<CardId>) : LearningCommand

    data object ResetLearning : LearningCommand
}

/**
 * Process-memory only: never saved to the database or SavedStateHandle.
 * [previous] is the learning payload before [classifiedCardId] was classified. [savedRevision] is the
 * saved revision the token is valid against; any other commit after it makes the token stale, so restoring
 * [previous] can never overwrite newer learning (UND-12). Null only for pure reducer use without a store.
 */
data class UndoToken(
    val previous: LearningState,
    val sessionId: SessionId,
    val classifiedCardId: CardId,
    val classificationCommandId: String,
    val savedRevision: Long? = null,
)
