package com.koreansignswipe.domain.model

enum class StudyMethod { SWIPE, QUIZ }

/**
 * One answered card. [previousNextReviewAtMs] is null for a card studied for the first time
 * ([fromLevel] = 0). Saved in the same transaction as the record it changed.
 */
data class StudyHistoryEntry(
    val cardId: CardId,
    val method: StudyMethod,
    val correct: Boolean,
    val atMs: Long,
    val fromLevel: Int,
    val toLevel: Int,
    val previousNextReviewAtMs: Long?,
    val nextReviewAtMs: Long,
)
