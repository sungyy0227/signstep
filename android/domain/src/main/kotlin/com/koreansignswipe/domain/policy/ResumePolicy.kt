package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.StoreFailure

/** Where a cold start (or a successful read retry) lands. */
sealed interface ResumeTarget {
    data class ReadFailure(val reason: StoreFailure) : ResumeTarget
    data class AnswerPending(val sessionId: SessionId, val cardId: CardId) : ResumeTarget
    data object Onboarding : ResumeTarget
    data object Home : ResumeTarget
}

/** PRD 4.2/8.1: read failure, then an unconfirmed answer, then onboarding, then home (which offers Continue). */
object ResumePolicy {
    fun resolve(learning: ReadLearningResult, onboardingComplete: Boolean): ResumeTarget {
        val state = when (learning) {
            is ReadLearningResult.Unavailable -> return ResumeTarget.ReadFailure(learning.reason)
            is ReadLearningResult.Loaded -> learning.learning.state
        }
        if (state.invariantViolations().isNotEmpty()) return ResumeTarget.ReadFailure(StoreFailure.CORRUPTED)
        val pending = state.pendingAnswer
        val session = state.session
        return when {
            pending != null && session != null -> ResumeTarget.AnswerPending(session.id, pending)
            !onboardingComplete -> ResumeTarget.Onboarding
            else -> ResumeTarget.Home
        }
    }
}
