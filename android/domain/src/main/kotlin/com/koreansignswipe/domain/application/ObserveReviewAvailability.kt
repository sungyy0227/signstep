package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.LearningRecord

/**
 * When the "ready" counts change by time alone (QUIZ-12): the earliest review time still ahead.
 * A card due exactly now is already ready, so only times strictly after [nowMs] count. Screens wait
 * until then on their own scheduler and refresh again on resume; there is no alarm or server.
 */
object ObserveReviewAvailability {
    fun nextDueAfter(records: Collection<LearningRecord>, nowMs: Long): Long? =
        records.asSequence().map { it.nextReviewAtMs }.filter { it > nowMs }.minOrNull()
}
