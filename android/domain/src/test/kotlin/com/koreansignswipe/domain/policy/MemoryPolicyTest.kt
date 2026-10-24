package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.MemoryStage
import com.koreansignswipe.domain.model.StudyHistoryEntry
import com.koreansignswipe.domain.model.StudyMethod.QUIZ
import com.koreansignswipe.domain.model.StudyMethod.SWIPE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** MEM-01~07: the level rules of SRS 5.5, with the same numbers as src/learning.js. */
class MemoryPolicyTest {
    private val day = 86_400_000L
    private val now = 1_000_000_000L
    private val g01 = CardId("g01")

    private fun record(level: Int, nextReviewAtMs: Long, correct: Int = 0, wrong: Int = 0, everMissed: Boolean = false) =
        LearningRecord(g01, level, nextReviewAtMs, nextReviewAtMs - 1, correct, wrong, everMissed)

    @Test fun swipeFirstKnownStartsAtThree() { // MEM-01
        val outcome = MemoryPolicy.apply(g01, null, correct = true, method = SWIPE, nowMs = now)
        assertEquals(LearningRecord(g01, 3, now + 7 * day, now, 1, 0, false), outcome.record)
        assertEquals(StudyHistoryEntry(g01, SWIPE, true, now, 0, 3, null, now + 7 * day), outcome.history)
        val quiz = MemoryPolicy.apply(g01, null, correct = true, method = QUIZ, nowMs = now).record
        assertEquals(2, quiz.level) // a four-choice answer can be a lucky guess
        assertEquals(now + 3 * day, quiz.nextReviewAtMs)
    }

    @Test fun firstWrongStartsAtOne() { // MEM-02
        listOf(SWIPE, QUIZ).forEach { method ->
            val outcome = MemoryPolicy.apply(g01, null, correct = false, method = method, nowMs = now)
            assertEquals(LearningRecord(g01, 1, now + day, now, 0, 1, true), outcome.record)
            assertEquals(StudyHistoryEntry(g01, method, false, now, 0, 1, null, now + day), outcome.history)
        }
    }

    @Test fun dueCorrectRaisesOneLevel() { // MEM-03
        var current = MemoryPolicy.apply(g01, null, correct = false, method = SWIPE, nowMs = now).record
        listOf(2 to 3, 3 to 7, 4 to 14, 5 to 30).forEach { (level, days) ->
            val at = current.nextReviewAtMs // exactly due counts as due
            val outcome = MemoryPolicy.apply(g01, current, correct = true, method = SWIPE, nowMs = at)
            assertEquals(level, outcome.record.level)
            assertEquals(at + days * day, outcome.record.nextReviewAtMs)
            assertEquals(current.level, outcome.history.fromLevel)
            assertEquals(current.nextReviewAtMs, outcome.history.previousNextReviewAtMs)
            current = outcome.record
        }
        assertEquals(4, current.correctCount)
        assertTrue("the first miss is never forgotten", current.everMissed)
    }

    @Test fun earlyCorrectKeepsLevelAndDate() { // MEM-04
        var current = record(level = 3, nextReviewAtMs = now + 7 * day, correct = 1)
        repeat(3) { i ->
            val outcome = MemoryPolicy.apply(g01, current, correct = true, method = QUIZ, nowMs = now + i)
            assertEquals(3, outcome.record.level)
            assertEquals(now + 7 * day, outcome.record.nextReviewAtMs)
            assertEquals(now + i, outcome.record.lastStudiedAtMs)
            assertEquals(3, outcome.history.fromLevel)
            assertEquals(3, outcome.history.toLevel)
            current = outcome.record
        }
        assertEquals("early answers still count as correct", 4, current.correctCount)
    }

    @Test fun levelFiveStaysWithThirtyDays() { // MEM-05
        val outcome = MemoryPolicy.apply(g01, record(level = 5, nextReviewAtMs = now), correct = true, method = SWIPE, nowMs = now)
        assertEquals(5, outcome.record.level)
        assertEquals(now + 30 * day, outcome.record.nextReviewAtMs)
        assertEquals(MemoryStage.MASTERED, outcome.record.stage)
    }

    @Test fun anyWrongResetsToOne() { // MEM-06
        (1..5).forEach { level ->
            val before = record(level = level, nextReviewAtMs = now + day, correct = 2)
            val outcome = MemoryPolicy.apply(g01, before, correct = false, method = QUIZ, nowMs = now)
            assertEquals(LearningRecord(g01, 1, now + day, now, 2, 1, true), outcome.record)
            assertEquals(level, outcome.history.fromLevel)
        }
    }

    @Test fun intervalsComeFromConfig() { // MEM-07
        val config = MemoryConfig(intervalsDays = listOf(2, 4, 8), startOnCorrect = mapOf(SWIPE to 2, QUIZ to 1), startOnWrong = 1)
        val first = MemoryPolicy.apply(g01, null, correct = true, method = SWIPE, nowMs = now, config = config).record
        assertEquals(2, first.level)
        assertEquals(now + 4 * day, first.nextReviewAtMs)
        val top = MemoryPolicy.apply(g01, first.copy(level = 3, nextReviewAtMs = now), correct = true, method = SWIPE, nowMs = now, config = config).record
        assertEquals("the last configured level is the maximum", 3, top.level)
        assertEquals(now + 8 * day, top.nextReviewAtMs)
        assertEquals(listOf(1, 3, 7, 14, 30), MemoryConfig.DEFAULT.intervalsDays)
    }

    @Test fun reviewAndKnownAreViewsOfTheLevel() {
        assertEquals(listOf(true, true, false, false, false), (1..5).map { record(it, now).isReview })
        assertEquals(listOf(MemoryStage.LEARNING, MemoryStage.LEARNING, MemoryStage.ALMOST_THERE, MemoryStage.ALMOST_THERE, MemoryStage.MASTERED),
            (1..5).map { record(it, now).stage })
        assertTrue(record(1, now).isDueAt(now))
        assertFalse(record(1, now).isDueAt(now - 1))
    }
}
