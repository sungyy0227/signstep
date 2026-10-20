package com.koreansignswipe.domain.model

enum class SessionMode { NEW, REVIEW, BROWSE }

/** What the learner asked for. Stored as the session origin; the chosen card ids are frozen separately. */
sealed interface SessionRequest {
    val mode: SessionMode

    /** Unlearned or due cards of one category. */
    data class NewInCategory(val categoryId: CategoryId) : SessionRequest {
        override val mode get() = SessionMode.NEW
    }

    /** Free study of one fixed set (ID order, chunks of 10) regardless of status or dates. */
    data class Browse(val categoryId: CategoryId, val setIndex: Int) : SessionRequest {
        override val mode get() = SessionMode.BROWSE
    }

    /** Manual review, allowed before the due time. */
    data class Review(val scope: ReviewScope) : SessionRequest {
        override val mode get() = SessionMode.REVIEW
    }
}

sealed interface ReviewScope {
    /** Every card whose current status is REVIEW. */
    data object All : ReviewScope

    /** Cards marked REVIEW in [sessionId]; only those still REVIEW now are selected. */
    data class Session(val sessionId: SessionId, val cardIds: List<CardId>) : ReviewScope
}
