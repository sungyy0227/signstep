package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.Exclusion
import com.koreansignswipe.domain.model.ExclusionReason
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.SessionLifecycle

/** Retires unavailable session cards without erasing a learner's records, history or study days. */
object CatalogSessionPolicy {
    fun reconcile(state: LearningState, available: Set<CardId>): LearningState {
        val session = state.session ?: return state
        val removed = session.cardIds.filterNot { it in available }
        if (removed.isEmpty()) return state
        val kept = session.cardIds.filter { it in available }
        val results = session.results.filterKeys { it in available }
        return state.copy(
            session = session.copy(
                cardIds = kept,
                cursor = results.size,
                results = results,
                exclusions = session.exclusions + removed.map { Exclusion(it, ExclusionReason.CONTENT_REMOVED) },
                lifecycle = if (results.size == kept.size) SessionLifecycle.COMPLETED else SessionLifecycle.ACTIVE,
            ),
            pendingAnswer = state.pendingAnswer?.takeIf { it in available },
        )
    }
}
