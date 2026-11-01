package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.Exclusion
import com.koreansignswipe.domain.model.ExclusionReason
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.Session
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.StudyMethod
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.domain.model.UndoToken
import com.koreansignswipe.domain.port.LocalDateProvider

/**
 * Pure learning transitions (PRD 5.2/5.3, 7). Time and the new session id are inputs, so a Retry of
 * the same envelope recomputes nothing. Only StartSession needs [newSessionId]; others ignore it.
 */
object LearningReducer {
    fun reduce(
        state: LearningState,
        command: LearningCommand,
        processedAtMs: Long,
        newSessionId: SessionId?,
        studyDate: LocalDateKey = LocalDateProvider.UTC.dateOf(processedAtMs),
    ): TransitionResult {
        if (state.invariantViolations().isNotEmpty()) return reject(RejectionReason.INVALID_STATE)
        val result = when (command) {
            is LearningCommand.StartSession -> start(state, command, processedAtMs, newSessionId)
            is LearningCommand.Classify -> classify(state, command, processedAtMs, studyDate)
            is LearningCommand.AcknowledgeAnswer -> acknowledge(state, command)
            is LearningCommand.Undo -> undo(state, command)
            is LearningCommand.CorrectKnownToReview -> correct(state, command, processedAtMs, studyDate)
            is LearningCommand.SkipImage -> skip(state, command)
            is LearningCommand.AnswerQuiz -> answerQuiz(state, command, processedAtMs, studyDate)
            is LearningCommand.ReconcileCatalog -> TransitionResult.Applied(
                CatalogSessionPolicy.reconcile(state, command.availableCardIds), UndoEffect.Expire)
            LearningCommand.ResetLearning -> TransitionResult.Applied(LearningState.EMPTY, UndoEffect.Expire)
        }
        // Defensive: a computed state that breaks an invariant is never handed to the store.
        if (result is TransitionResult.Applied && result.next.invariantViolations().isNotEmpty()) {
            return reject(RejectionReason.INVALID_STATE)
        }
        return result
    }

    private fun start(state: LearningState, command: LearningCommand.StartSession, at: Long, id: SessionId?): TransitionResult {
        val ids = command.cardIds
        return when {
            id == null -> reject(RejectionReason.MISSING_SESSION_ID)
            state.pendingAnswer != null -> reject(RejectionReason.ANSWER_PENDING)
            ids.isEmpty() -> reject(RejectionReason.NO_AVAILABLE_CARDS)
            ids.toSet().size != ids.size || ids.size > SelectionPolicy.MAX_SESSION_CARDS -> reject(RejectionReason.INVALID_SELECTION)
            state.session?.lifecycle == SessionLifecycle.ACTIVE && !command.replaceActive -> reject(RejectionReason.ACTIVE_SESSION_EXISTS)
            else -> TransitionResult.Applied(
                state.copy(
                    session = Session(id, command.request, ids, cursor = 0, initialCount = ids.size,
                        exclusions = emptyList(), results = emptyMap(), lifecycle = SessionLifecycle.ACTIVE, startedAtMs = at),
                    pendingAnswer = null,
                ),
                UndoEffect.Expire,
            )
        }
    }

    private fun classify(state: LearningState, command: LearningCommand.Classify, at: Long, day: LocalDateKey): TransitionResult {
        if (state.pendingAnswer != null) return reject(RejectionReason.ANSWER_PENDING)
        val session = activeSession(state, command.sessionId) ?: return sessionRejection(state, command.sessionId)
        if (session.currentCardId != command.cardId) return reject(RejectionReason.NOT_CURRENT_CARD)
        val cursor = session.cursor + 1
        // The session keeps this choice; the record and history follow the memory levels (SRS 5.5).
        val memory = MemoryPolicy.apply(command.cardId, state.records[command.cardId], command.status == LearningStatus.KNOWN,
            StudyMethod.SWIPE, at)
        val next = state.copy(
            records = state.records + (command.cardId to memory.record),
            session = session.copy(
                cursor = cursor,
                results = session.results + (command.cardId to command.status),
                lifecycle = if (cursor == session.cardIds.size) SessionLifecycle.COMPLETED else SessionLifecycle.ACTIVE,
            ),
            pendingAnswer = command.cardId.takeIf { command.status == LearningStatus.REVIEW },
            history = state.history + memory.history,
            studyDays = state.studyDays + (day to (state.studyDays[day] ?: 0) + 1),
        )
        return TransitionResult.Applied(next, UndoEffect.Issue(state, session.id, command.cardId))
    }

    private fun acknowledge(state: LearningState, command: LearningCommand.AcknowledgeAnswer): TransitionResult = when {
        state.pendingAnswer == null -> reject(RejectionReason.NO_PENDING_ANSWER)
        state.session?.id != command.sessionId -> reject(RejectionReason.SESSION_MISMATCH)
        state.pendingAnswer != command.cardId -> reject(RejectionReason.NOT_CURRENT_CARD)
        else -> TransitionResult.Applied(state.copy(pendingAnswer = null), UndoEffect.Keep)
    }

    /** Valid only while the token's classification is still the latest one of the same session. */
    private fun undo(state: LearningState, command: LearningCommand.Undo): TransitionResult =
        if (isLatest(state, command.token)) TransitionResult.Applied(command.token.previous, UndoEffect.Expire)
        else reject(RejectionReason.INVALID_UNDO)

    /**
     * Replays the latest KNOWN choice as REVIEW from the state before it, in one transition: the record,
     * history and session result are the left choice's, and the new Undo still points before "I know it".
     */
    private fun correct(state: LearningState, command: LearningCommand.CorrectKnownToReview, at: Long, day: LocalDateKey): TransitionResult {
        val token = command.token
        val valid = token.classifiedCardId == command.cardId && state.pendingAnswer == null &&
            state.session?.results?.get(command.cardId) == LearningStatus.KNOWN && isLatest(state, token)
        if (!valid) return reject(RejectionReason.INVALID_CORRECTION)
        return classify(token.previous, LearningCommand.Classify(token.sessionId, command.cardId, LearningStatus.REVIEW), at, day)
            .takeIf { it is TransitionResult.Applied } ?: reject(RejectionReason.INVALID_CORRECTION)
    }

    private fun isLatest(state: LearningState, token: UndoToken): Boolean {
        val session = state.session
        val previous = token.previous.session
        return session != null && previous != null &&
            session.id == token.sessionId && previous.id == token.sessionId &&
            session.lastClassifiedCardId == token.classifiedCardId &&
            previous.currentCardId == token.classifiedCardId &&
            previous.cursor == session.cursor - 1 && previous.cardIds == session.cardIds &&
            token.previous.invariantViolations().isEmpty()
    }

    /** A quiz answer moves the card's memory level by the QUIZ rules; the swipe session is untouched and Undo ends. */
    private fun answerQuiz(state: LearningState, command: LearningCommand.AnswerQuiz, at: Long, day: LocalDateKey): TransitionResult {
        val memory = MemoryPolicy.apply(command.cardId, state.records[command.cardId], command.chosenId == command.cardId, StudyMethod.QUIZ, at)
        return TransitionResult.Applied(
            state.copy(
                records = state.records + (command.cardId to memory.record),
                history = state.history + memory.history,
                studyDays = state.studyDays + (day to (state.studyDays[day] ?: 0) + 1),
            ),
            UndoEffect.Expire,
        )
    }

    /** Removes the current card from the session; records are neither created nor deleted. */
    private fun skip(state: LearningState, command: LearningCommand.SkipImage): TransitionResult {
        if (state.pendingAnswer != null) return reject(RejectionReason.ANSWER_PENDING)
        val session = activeSession(state, command.sessionId) ?: return sessionRejection(state, command.sessionId)
        if (session.currentCardId != command.cardId) return reject(RejectionReason.NOT_CURRENT_CARD)
        val remaining = session.cardIds - command.cardId
        val next = session.copy(
            cardIds = remaining,
            exclusions = session.exclusions + Exclusion(command.cardId, ExclusionReason.IMAGE_UNAVAILABLE),
            lifecycle = if (session.cursor == remaining.size) SessionLifecycle.COMPLETED else SessionLifecycle.ACTIVE,
        )
        return TransitionResult.Applied(state.copy(session = next), UndoEffect.Expire)
    }

    private fun activeSession(state: LearningState, id: SessionId): Session? =
        state.session?.takeIf { it.id == id && it.lifecycle == SessionLifecycle.ACTIVE }

    private fun sessionRejection(state: LearningState, id: SessionId): TransitionResult.Rejected {
        val session = state.session
        return if (session != null && session.id != id) reject(RejectionReason.SESSION_MISMATCH)
        else reject(RejectionReason.NO_ACTIVE_SESSION)
    }

    private fun reject(reason: RejectionReason) = TransitionResult.Rejected(reason)
}
