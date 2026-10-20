package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionRequest

/** Chooses and orders the fixed card ids of a new session (PRD 5.1). Pure: no clock, no I/O. */
object SelectionPolicy {
    const val MAX_SESSION_CARDS = 10
    const val SET_SIZE = 10

    fun select(cards: List<Card>, records: Map<CardId, LearningRecord>, request: SessionRequest, nowMs: Long): List<CardId> {
        val catalog = cards.distinctBy { it.id }
        val nextReview = { card: Card -> records[card.id]?.nextReviewAtMs ?: 0L }
        val ordered = when (request) {
            is SessionRequest.NewInCategory -> catalog
                .filter { it.categoryId == request.categoryId }
                .filter { records[it.id]?.isDueAt(nowMs) ?: true }
                .sortedWith(compareBy<Card>({ newPriority(records[it.id]) }, nextReview, { it.id }))
            is SessionRequest.Browse -> catalog
                .filter { it.categoryId == request.categoryId }
                .sortedBy { it.id }
                .chunked(SET_SIZE)
                .getOrElse(request.setIndex) { emptyList() }
            is SessionRequest.Review -> {
                val scope = (request.scope as? ReviewScope.Session)?.cardIds?.toSet()
                catalog
                    .filter { scope == null || it.id in scope }
                    .filter { records[it.id]?.status == LearningStatus.REVIEW }
                    .sortedWith(compareBy(nextReview, { it.id }))
            }
        }
        return ordered.map { it.id }.take(MAX_SESSION_CARDS)
    }

    /** Due REVIEW first, then never learned, then due KNOWN. */
    private fun newPriority(record: LearningRecord?): Int = when (record?.status) {
        LearningStatus.REVIEW -> 0
        null -> 1
        LearningStatus.KNOWN -> 2
    }
}
