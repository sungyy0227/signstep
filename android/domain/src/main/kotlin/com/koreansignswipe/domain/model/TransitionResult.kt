package com.koreansignswipe.domain.model

/** Pure reducer output. A rejection never carries a partially changed state. */
sealed interface TransitionResult {
    data class Applied(val next: LearningState, val undo: UndoEffect) : TransitionResult
    data class Rejected(val reason: RejectionReason) : TransitionResult
}

/** What a committed change does to the in-memory Undo token. */
sealed interface UndoEffect {
    /** A successful classification replaces the token; the command id is attached by the caller. */
    data class Issue(val previous: LearningState, val sessionId: SessionId, val classifiedCardId: CardId) : UndoEffect {
        fun token(classificationCommandId: String, savedRevision: Long? = null) =
            UndoToken(previous, sessionId, classifiedCardId, classificationCommandId, savedRevision)
    }

    /** Answer confirmation keeps the token. */
    data object Keep : UndoEffect

    /** Undo, a new or replaced session, skip and reset end it. */
    data object Expire : UndoEffect
}

enum class RejectionReason {
    INVALID_STATE,
    MISSING_SESSION_ID,
    NO_AVAILABLE_CARDS,
    INVALID_SELECTION,
    ACTIVE_SESSION_EXISTS,
    NO_ACTIVE_SESSION,
    SESSION_MISMATCH,
    NOT_CURRENT_CARD,
    ANSWER_PENDING,
    NO_PENDING_ANSWER,
    INVALID_UNDO,
    INVALID_CORRECTION,
}
