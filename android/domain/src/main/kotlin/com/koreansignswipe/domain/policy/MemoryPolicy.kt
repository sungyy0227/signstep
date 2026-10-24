package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.MemoryLevel
import com.koreansignswipe.domain.model.StudyHistoryEntry
import com.koreansignswipe.domain.model.StudyMethod

/** The one place for the spaced-repetition numbers (SRS 5.5): level n waits intervalsDays[n - 1] days. */
data class MemoryConfig(
    val intervalsDays: List<Int> = listOf(1, 3, 7, 14, 30),
    val startOnCorrect: Map<StudyMethod, Int> = mapOf(StudyMethod.SWIPE to 3, StudyMethod.QUIZ to 2),
    val startOnWrong: Int = 1,
) {
    val maxLevel: Int get() = intervalsDays.size

    init {
        require(intervalsDays.isNotEmpty() && intervalsDays.all { it > 0 }) { "intervals must be positive days" }
        require(StudyMethod.entries.all { startOnCorrect[it] in 1..intervalsDays.size }) { "every method needs a start level" }
        require(startOnWrong in 1..intervalsDays.size) { "wrong answers must start at a stored level" }
    }

    fun intervalMs(level: Int): Long = intervalsDays[level - 1] * DAY_MS

    companion object {
        val DEFAULT = MemoryConfig()
        const val DAY_MS = 86_400_000L
    }
}

data class MemoryOutcome(val record: LearningRecord, val history: StudyHistoryEntry)

/**
 * SRS 5.5. A wrong answer always restarts at [MemoryConfig.startOnWrong]; a first correct answer starts at the
 * method's level; a correct answer on or after the review date climbs one level (capped at the last); a correct
 * answer before it changes neither level nor date, so repeating a word the same day never inflates it.
 */
object MemoryPolicy {
    fun apply(
        cardId: CardId,
        record: LearningRecord?,
        correct: Boolean,
        method: StudyMethod,
        nowMs: Long,
        config: MemoryConfig = MemoryConfig.DEFAULT,
    ): MemoryOutcome {
        val level = when {
            !correct -> config.startOnWrong
            record == null -> config.startOnCorrect.getValue(method)
            record.isDueAt(nowMs) -> minOf(record.level + 1, config.maxLevel)
            else -> record.level
        }
        val early = correct && record != null && !record.isDueAt(nowMs)
        val nextReviewAtMs = if (early && record != null) record.nextReviewAtMs else nowMs + config.intervalMs(level)
        val updated = LearningRecord(
            cardId = cardId,
            level = level,
            nextReviewAtMs = nextReviewAtMs,
            lastStudiedAtMs = nowMs,
            correctCount = (record?.correctCount ?: 0) + if (correct) 1 else 0,
            wrongCount = (record?.wrongCount ?: 0) + if (correct) 0 else 1,
            everMissed = record?.everMissed == true || !correct,
        )
        val entry = StudyHistoryEntry(cardId, method, correct, nowMs, record?.level ?: MemoryLevel.NEW, level,
            record?.nextReviewAtMs, nextReviewAtMs)
        return MemoryOutcome(updated, entry)
    }
}
