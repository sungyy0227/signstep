package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.Exclusion
import com.koreansignswipe.domain.model.ExclusionReason
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningCommand.AcknowledgeAnswer
import com.koreansignswipe.domain.model.LearningCommand.Classify
import com.koreansignswipe.domain.model.LearningCommand.CorrectKnownToReview
import com.koreansignswipe.domain.model.LearningCommand.SkipImage
import com.koreansignswipe.domain.model.LearningCommand.StartSession
import com.koreansignswipe.domain.model.LearningCommand.Undo
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StudyHistoryEntry
import com.koreansignswipe.domain.model.StudyMethod
import com.koreansignswipe.domain.model.StudyMethod.SWIPE
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.fixtures.FixtureCards.FOOD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningReducerTest {
    private val now = 1_000L
    private val s1 = SessionId("s1")
    private val g01 = CardId("g01")
    private val g02 = CardId("g02")
    private val g03 = CardId("g03")
    private val food = SessionRequest.NewInCategory(FOOD)

    /** A record that has never been answered since it reached [level]; counts start at zero. */
    private fun rec(id: CardId, level: Int, nextReviewAtMs: Long, lastStudiedAtMs: Long) =
        LearningRecord(id, level, nextReviewAtMs, lastStudiedAtMs, 0, 0, false)

    private fun reduce(state: LearningState, command: LearningCommand, at: Long = now, sessionId: SessionId? = null) =
        LearningReducer.reduce(state, command, at, sessionId)

    private fun applied(state: LearningState, command: LearningCommand, at: Long = now, sessionId: SessionId? = null) =
        reduce(state, command, at, sessionId) as? TransitionResult.Applied
            ?: error("expected Applied for $command, got ${reduce(state, command, at, sessionId)}")

    private fun started(cards: List<CardId>, from: LearningState = LearningState.EMPTY) =
        applied(from, StartSession(food, cards), sessionId = s1).next

    private fun rejected(reason: RejectionReason, state: LearningState, command: LearningCommand, sessionId: SessionId? = null) {
        val before = state.copy()
        assertEquals(command.toString(), TransitionResult.Rejected(reason), reduce(state, command, sessionId = sessionId))
        assertEquals("input state must stay untouched", before, state)
    }

    @Test fun startSessionFreezesOrderAtCursorZero() {
        val result = applied(LearningState.EMPTY, StartSession(food, listOf(g03, g01, g02)), sessionId = s1)
        val session = requireNotNull(result.next.session)
        assertEquals(s1, session.id)
        assertEquals(food, session.origin)
        assertEquals(listOf(g03, g01, g02), session.cardIds)
        assertEquals(0, session.cursor)
        assertEquals(3, session.initialCount)
        assertEquals(SessionLifecycle.ACTIVE, session.lifecycle)
        assertEquals(now, session.startedAtMs)
        assertEquals(UndoEffect.Expire, result.undo)
    }

    @Test fun startSessionNeedsIdAndRealSelection() { // SEL-03: never an empty session
        rejected(RejectionReason.MISSING_SESSION_ID, LearningState.EMPTY, StartSession(food, listOf(g01)))
        rejected(RejectionReason.NO_AVAILABLE_CARDS, LearningState.EMPTY, StartSession(food, emptyList()), s1)
        rejected(RejectionReason.INVALID_SELECTION, LearningState.EMPTY, StartSession(food, listOf(g01, g01)), s1)
        val eleven = (1..11).map { CardId("c$it") }
        rejected(RejectionReason.INVALID_SELECTION, LearningState.EMPTY, StartSession(food, eleven), s1)
    }

    @Test fun replacingActiveSessionNeedsExplicitChoiceAndKeepsRecords() {
        val active = applied(started(listOf(g01, g02)), Classify(s1, g01, KNOWN)).next
        rejected(RejectionReason.ACTIVE_SESSION_EXISTS, active, StartSession(food, listOf(g03)), SessionId("s2"))
        val replaced = applied(active, StartSession(food, listOf(g03), replaceActive = true), sessionId = SessionId("s2")).next
        assertEquals(SessionId("s2"), replaced.session?.id)
        assertEquals(active.records, replaced.records)
    }

    @Test fun leftCreatesPendingAnswer() { // QUIZ-03
        val before = started(listOf(g01, g02, g03))
        val result = applied(before, Classify(s1, g01, REVIEW))
        val after = result.next
        assertEquals(LearningRecord(g01, 1, 86_401_000L, 1_000L, 0, 1, true), after.records[g01])
        assertEquals(listOf(StudyHistoryEntry(g01, SWIPE, false, 1_000L, 0, 1, null, 86_401_000L)), after.history)
        assertEquals(mapOf(g01 to REVIEW), after.session?.results)
        assertEquals(1, after.session?.cursor)
        assertEquals(g01, after.pendingAnswer)
        assertEquals(SessionLifecycle.ACTIVE, after.session?.lifecycle)
        assertEquals(UndoEffect.Issue(before, s1, g01), result.undo)
    }

    @Test fun rightSchedulesKnownWithoutAnswer() { // QUIZ-02
        val after = applied(started(listOf(g01, g02)), Classify(s1, g01, KNOWN)).next
        assertEquals(LearningRecord(g01, 3, 604_801_000L, 1_000L, 1, 0, false), after.records[g01])
        assertEquals(listOf(StudyHistoryEntry(g01, SWIPE, true, 1_000L, 0, 3, null, 604_801_000L)), after.history)
        assertNull(after.pendingAnswer)
        assertEquals(1, after.session?.cursor)
        assertEquals(g02, after.session?.currentCardId)
    }

    @Test fun pendingAnswerBlocksClassifyReplaceAndSkip() { // QUIZ-04
        val pending = applied(started(listOf(g01, g02)), Classify(s1, g01, REVIEW)).next
        rejected(RejectionReason.ANSWER_PENDING, pending, Classify(s1, g02, KNOWN))
        rejected(RejectionReason.ANSWER_PENDING, pending, StartSession(food, listOf(g03), replaceActive = true), SessionId("s2"))
        rejected(RejectionReason.ANSWER_PENDING, pending, SkipImage(s1, g02))
        assertEquals(1, pending.records.size)
    }

    @Test fun acknowledgeClearsOnlyPendingAnswer() { // QUIZ-05
        val pending = applied(started(listOf(g01, g02)), Classify(s1, g01, REVIEW)).next
        val result = applied(pending, AcknowledgeAnswer(s1, g01), at = 999_999L)
        assertEquals(pending.copy(pendingAnswer = null), result.next)
        assertEquals(UndoEffect.Keep, result.undo)
        rejected(RejectionReason.NO_PENDING_ANSWER, result.next, AcknowledgeAnswer(s1, g01))
    }

    @Test fun lastLeftCompletesButKeepsAnswerPending() { // QUIZ-06
        val last = applied(applied(started(listOf(g01, g02)), Classify(s1, g01, KNOWN)).next, Classify(s1, g02, REVIEW)).next
        assertEquals(SessionLifecycle.COMPLETED, last.session?.lifecycle)
        assertEquals(g02, last.pendingAnswer)
        val confirmed = applied(last, AcknowledgeAnswer(s1, g02)).next
        assertEquals(SessionLifecycle.COMPLETED, confirmed.session?.lifecycle)
        assertNull(confirmed.pendingAnswer)
    }

    @Test fun invalidCurrentCardDoesNotMutate() { // QUIZ-08
        val active = started(listOf(g01, g02))
        rejected(RejectionReason.NOT_CURRENT_CARD, active, Classify(s1, g02, KNOWN))
        rejected(RejectionReason.SESSION_MISMATCH, active, Classify(SessionId("other"), g01, KNOWN))
        rejected(RejectionReason.NOT_CURRENT_CARD, active, SkipImage(s1, g02))
        rejected(RejectionReason.NO_ACTIVE_SESSION, LearningState.EMPTY, Classify(s1, g01, KNOWN))
        val pending = applied(active, Classify(s1, g01, REVIEW)).next
        rejected(RejectionReason.NOT_CURRENT_CARD, pending, AcknowledgeAnswer(s1, g02))
        rejected(RejectionReason.SESSION_MISMATCH, pending, AcknowledgeAnswer(SessionId("other"), g01))
        val completed = applied(applied(pending, AcknowledgeAnswer(s1, g01)).next, Classify(s1, g02, KNOWN)).next
        rejected(RejectionReason.NO_ACTIVE_SESSION, completed, Classify(s1, g02, KNOWN))
        val contradictory = active.copy(pendingAnswer = g02)
        rejected(RejectionReason.INVALID_STATE, contradictory, Classify(s1, g01, KNOWN))
    }

    @Test fun reclassifyKeepsOneLatestRecord() { // QUIZ-09 with the level rules of MEM-04/06
        val history = LearningState(records = mapOf(
            g01 to rec(g01, 3, 604_800_000L, 0L),
            g02 to rec(g02, 1, 86_400_000L, 0L),
        ))
        val left = applied(started(listOf(g01, g02), from = history), Classify(s1, g01, REVIEW)).next
        val right = applied(applied(left, AcknowledgeAnswer(s1, g01)).next, Classify(s1, g02, KNOWN), at = 2_000L).next
        assertEquals(LearningRecord(g01, 1, 86_401_000L, 1_000L, 0, 1, true), right.records[g01])
        // Known before the review date: level and date stay, the answer still counts.
        assertEquals(LearningRecord(g02, 1, 86_400_000L, 2_000L, 1, 0, false), right.records[g02])
        assertEquals(2, right.records.size)
        assertEquals(listOf(3 to 1, 1 to 1), right.history.map { it.fromLevel to it.toLevel })
    }

    @Test fun undoRestoresLevelCountsHistory() { // MEM-08
        val before = started(listOf(g01, g02), from = LearningState(records = mapOf(g01 to rec(g01, 4, 500L, 0L))))
        val classified = applied(before, Classify(s1, g01, REVIEW))
        assertEquals(1, classified.next.records.getValue(g01).level)
        assertEquals(1, classified.next.history.size)
        val restored = applied(classified.next, Undo((classified.undo as UndoEffect.Issue).token("cmd"))).next
        assertEquals(rec(g01, 4, 500L, 0L), restored.records[g01])
        assertEquals(emptyList<StudyHistoryEntry>(), restored.history)
        assertEquals(before, restored)
    }

    @Test fun undoRestoresStateBeforeClassification() { // UND-01..05 at the pure level
        val history = LearningState(records = mapOf(g01 to rec(g01, 3, 604_800_010L, 10L)))
        val before = started(listOf(g01, g02), from = history)
        val classified = applied(before, Classify(s1, g01, REVIEW))
        val token = (classified.undo as UndoEffect.Issue).token("cmd-1")
        val fromPending = applied(classified.next, Undo(token))
        assertEquals(before, fromPending.next)
        assertEquals(UndoEffect.Expire, fromPending.undo)
        val acknowledged = applied(classified.next, AcknowledgeAnswer(s1, g01)).next
        assertEquals(before, applied(acknowledged, Undo(token)).next)
        rejected(RejectionReason.INVALID_UNDO, fromPending.next, Undo(token))

        val first = applied(before, Classify(s1, g01, KNOWN))
        val lastBefore = first.next
        val last = applied(lastBefore, Classify(s1, g02, KNOWN))
        assertEquals(SessionLifecycle.COMPLETED, last.next.session?.lifecycle)
        val restored = applied(last.next, Undo((last.undo as UndoEffect.Issue).token("cmd-3"))).next
        assertEquals(lastBefore, restored)
        assertEquals(SessionLifecycle.ACTIVE, restored.session?.lifecycle)
        rejected(RejectionReason.INVALID_UNDO, last.next, Undo((first.undo as UndoEffect.Issue).token("cmd-2")))
    }

    @Test fun undoRestoresPreviousDates() { // UND-01: a card studied before gets its old level and dates back
        val old = rec(g01, 3, 604_800_010L, 10L)
        val before = started(listOf(g01, g02), from = LearningState(records = mapOf(g01 to old)))
        val classified = applied(before, Classify(s1, g01, KNOWN), at = 700_000_000L)
        assertEquals("a due correct answer raises the level", 4, classified.next.records.getValue(g01).level)
        val restored = applied(classified.next, Undo((classified.undo as UndoEffect.Issue).token("cmd"))).next
        assertEquals(old, restored.records[g01])
        assertEquals(0, restored.session?.cursor)
    }

    @Test fun didntKnowCorrectsAtomicallyToReview() { // FR-26, AC-26
        val before = started(listOf(g01, g02))
        val known = applied(before, Classify(s1, g01, KNOWN))
        val token = (known.undo as UndoEffect.Issue).token("cmd-known")
        val corrected = applied(known.next, CorrectKnownToReview(token, g01), at = 2_000L)
        // One wrong answer from the state before "I know it": the correct answer is not counted.
        assertEquals(LearningRecord(g01, 1, 86_402_000L, 2_000L, 0, 1, true), corrected.next.records[g01])
        assertEquals(listOf(StudyHistoryEntry(g01, SWIPE, false, 2_000L, 0, 1, null, 86_402_000L)), corrected.next.history)
        assertEquals(mapOf(g01 to REVIEW), corrected.next.session?.results)
        assertEquals(1, corrected.next.session?.cursor)
        assertEquals("the answer opens like a left choice", g01, corrected.next.pendingAnswer)
        assertEquals("the new Undo points before I know it", UndoEffect.Issue(before, s1, g01), corrected.undo)
    }

    @Test fun undoAfterCorrectionRestoresBeforeKnown() { // AC-26
        val before = started(listOf(g01, g02))
        val known = applied(before, Classify(s1, g01, KNOWN))
        val corrected = applied(known.next, CorrectKnownToReview((known.undo as UndoEffect.Issue).token("k"), g01))
        val restored = applied(corrected.next, Undo((corrected.undo as UndoEffect.Issue).token("c"))).next
        assertEquals(before, restored)
    }

    @Test fun correctionNeedsTheLatestKnownChoice() {
        val before = started(listOf(g01, g02, g03))
        val known = applied(before, Classify(s1, g01, KNOWN))
        val token = (known.undo as UndoEffect.Issue).token("k")
        rejected(RejectionReason.INVALID_CORRECTION, known.next, CorrectKnownToReview(token, g02))
        val moved = applied(known.next, Classify(s1, g02, KNOWN)).next
        rejected(RejectionReason.INVALID_CORRECTION, moved, CorrectKnownToReview(token, g01))
        val review = applied(before, Classify(s1, g01, REVIEW))
        rejected(RejectionReason.INVALID_CORRECTION, review.next, CorrectKnownToReview((review.undo as UndoEffect.Issue).token("r"), g01))
    }

    private val oct25 = LocalDateKey("2026-10-25")

    @Test fun choicesCountTowardTheLocalStudyDay() { // STK-01: only saved choices count, confirming or skipping does not
        val start = started(listOf(g01, g02, g03))
        val left = LearningReducer.reduce(start, Classify(s1, g01, REVIEW), now, null, oct25) as TransitionResult.Applied
        assertEquals(mapOf(oct25 to 1), left.next.studyDays)
        val confirmed = applied(left.next, AcknowledgeAnswer(s1, g01)).next
        assertEquals(mapOf(oct25 to 1), confirmed.studyDays)
        val right = LearningReducer.reduce(confirmed, Classify(s1, g02, KNOWN), now, null, oct25) as TransitionResult.Applied
        assertEquals(mapOf(oct25 to 2), right.next.studyDays)
        val skipped = applied(right.next, SkipImage(s1, g03)).next
        assertEquals(mapOf(oct25 to 2), skipped.studyDays)
    }

    @Test fun undoToZeroRemovesStudyDay() { // STK-04
        val before = started(listOf(g01, g02))
        val classified = LearningReducer.reduce(before, Classify(s1, g01, KNOWN), now, null, oct25) as TransitionResult.Applied
        val undone = applied(classified.next, Undo((classified.undo as UndoEffect.Issue).token("c"))).next
        assertEquals("no study day is left behind", emptyMap<LocalDateKey, Int>(), undone.studyDays)
    }

    @Test fun correctionKeepsDayCount() { // STK-05
        val before = started(listOf(g01, g02))
        val known = LearningReducer.reduce(before, Classify(s1, g01, KNOWN), now, null, oct25) as TransitionResult.Applied
        val corrected = LearningReducer.reduce(known.next, CorrectKnownToReview((known.undo as UndoEffect.Issue).token("k"), g01), now, null, oct25)
            as TransitionResult.Applied
        assertEquals(mapOf(oct25 to 1), corrected.next.studyDays)
    }

    @Test fun resetClearsStudyDays() { // STK-06
        val studied = LearningState(studyDays = mapOf(oct25 to 4, LocalDateKey("2026-10-24") to 12))
        assertEquals(LearningState.EMPTY, applied(studied, LearningCommand.ResetLearning).next)
    }

    @Test fun nonPositiveDayCountIsAContradiction() {
        assertTrue(LearningState(studyDays = mapOf(oct25 to 0)).invariantViolations().isNotEmpty())
    }

    @Test fun quizAnswerUsesQuizLevelsAndCountsTowardStudyDay() { // MCQ-11, AC-32
        val right = LearningReducer.reduce(LearningState.EMPTY, LearningCommand.AnswerQuiz(g01, g01, "g01-def"), now, null, oct25)
            as TransitionResult.Applied
        assertEquals("a first right quiz answer starts at level 2", LearningRecord(g01, 2, 259_201_000L, 1_000L, 1, 0, false), right.next.records[g01])
        assertEquals(listOf(StudyHistoryEntry(g01, StudyMethod.QUIZ, true, 1_000L, 0, 2, null, 259_201_000L)), right.next.history)
        assertEquals(mapOf(oct25 to 1), right.next.studyDays)
        assertEquals("a quiz answer ends the swipe Undo", UndoEffect.Expire, right.undo)
        val wrong = LearningReducer.reduce(right.next, LearningCommand.AnswerQuiz(g02, g03, "g02-sit"), now, null, oct25) as TransitionResult.Applied
        assertEquals(LearningRecord(g02, 1, 86_401_000L, 1_000L, 0, 1, true), wrong.next.records[g02])
        assertEquals(mapOf(oct25 to 2), wrong.next.studyDays)
    }

    @Test fun quizAnswerLeavesTheSwipeSessionAlone() {
        val active = applied(started(listOf(g01, g02)), Classify(s1, g01, KNOWN)).next
        val answered = applied(active, LearningCommand.AnswerQuiz(g02, g01, "g02-def")).next
        assertEquals(active.session, answered.session)
        assertEquals(active.pendingAnswer, answered.pendingAnswer)
    }

    @Test fun skipRemovesCardWithoutRecord() {
        val history = LearningState(records = mapOf(g01 to rec(g01, 3, 604_800_010L, 10L)))
        val result = applied(started(listOf(g01, g02), from = history), SkipImage(s1, g01))
        val session = requireNotNull(result.next.session)
        assertEquals(listOf(g02), session.cardIds)
        assertEquals(listOf(Exclusion(g01, ExclusionReason.IMAGE_UNAVAILABLE)), session.exclusions)
        assertEquals(2, session.initialCount)
        assertEquals(0, session.cursor)
        assertEquals(history.records, result.next.records)
        assertEquals(UndoEffect.Expire, result.undo)
        val allSkipped = applied(result.next, SkipImage(s1, g02)).next.session
        assertEquals(SessionLifecycle.COMPLETED, allSkipped?.lifecycle)
        assertTrue(allSkipped?.cardIds?.isEmpty() == true)
        assertTrue(allSkipped?.results?.isEmpty() == true)
    }

    @Test fun resetClearsLearningOnly() {
        val pending = applied(started(listOf(g01, g02)), Classify(s1, g01, REVIEW)).next
        val result = applied(pending, LearningCommand.ResetLearning)
        assertEquals(LearningState.EMPTY, result.next)
        assertEquals(UndoEffect.Expire, result.undo)
    }
}
