package com.koreansignswipe.domain.model

/** One swipe or button choice in a session. A card's lasting state is its [LearningRecord] level. */
enum class LearningStatus { KNOWN, REVIEW }

/**
 * Current memory state of a studied card (SRS 5.5). Review (levels 1–2) and Known (3–5) are views of
 * [level], never stored separately; the past lives in [StudyHistoryEntry] rows.
 */
data class LearningRecord(
    val cardId: CardId,
    val level: Int,
    val nextReviewAtMs: Long,
    val lastStudiedAtMs: Long,
    val correctCount: Int,
    val wrongCount: Int,
    val everMissed: Boolean,
) {
    val isReview: Boolean get() = level <= MemoryLevel.LAST_REVIEW
    val isKnown: Boolean get() = !isReview
    val status: LearningStatus get() = if (isReview) LearningStatus.REVIEW else LearningStatus.KNOWN
    val stage: MemoryStage get() = MemoryStage.of(level)

    fun isDueAt(nowMs: Long): Boolean = nextReviewAtMs <= nowMs
}

enum class SessionLifecycle { ACTIVE, COMPLETED }

enum class ExclusionReason { IMAGE_UNAVAILABLE, CONTENT_REMOVED }

data class Exclusion(val cardId: CardId, val reason: ExclusionReason)

/**
 * A fixed, ordered session. [cursor] is the number of classified cards and equals [results] size;
 * the classified ids are exactly `cardIds.take(cursor)`.
 */
data class Session(
    val id: SessionId,
    val origin: SessionRequest,
    val cardIds: List<CardId>,
    val cursor: Int,
    val initialCount: Int,
    val exclusions: List<Exclusion>,
    val results: Map<CardId, LearningStatus>,
    val lifecycle: SessionLifecycle,
    val startedAtMs: Long,
) {
    val mode: SessionMode get() = origin.mode
    val currentCardId: CardId? get() = if (lifecycle == SessionLifecycle.ACTIVE) cardIds.getOrNull(cursor) else null
    val lastClassifiedCardId: CardId? get() = cardIds.getOrNull(cursor - 1)
}

/** Persistent learning data only. Preferences, Undo and UI state live elsewhere. */
data class LearningState(
    val records: Map<CardId, LearningRecord> = emptyMap(),
    val session: Session? = null,
    val pendingAnswer: CardId? = null,
    /** Append-only in normal use; Undo drops the entry of the undone choice and Reset clears it. */
    val history: List<StudyHistoryEntry> = emptyList(),
    /** Saved choices per local day (SRS 5.4); a day exists only while its count is at least 1. */
    val studyDays: Map<LocalDateKey, Int> = emptyMap(),
) {
    /** Contradictions that must be treated as a read failure, never repaired into an empty state. */
    fun invariantViolations(): List<String> = buildList {
        records.forEach { (key, record) ->
            if (key != record.cardId) add("record key $key holds ${record.cardId}")
            if (record.level !in MemoryLevel.FIRST..MemoryLevel.MAX) add("record $key level ${record.level} out of range")
            if (record.correctCount < 0 || record.wrongCount < 0) add("record $key has a negative count")
        }
        history.forEachIndexed { index, entry ->
            if (entry.fromLevel !in MemoryLevel.NEW..MemoryLevel.MAX || entry.toLevel !in MemoryLevel.FIRST..MemoryLevel.MAX) {
                add("history #$index level out of range")
            }
        }
        studyDays.forEach { (day, count) -> if (count < 1) add("study day $day has $count choices") }
        val s = session
        if (s != null) {
            if (s.cardIds.toSet().size != s.cardIds.size) add("duplicate session card ids")
            if (s.exclusions.map { it.cardId }.toSet().size != s.exclusions.size) add("duplicate exclusions")
            if (s.exclusions.any { it.cardId in s.cardIds }) add("excluded card still scheduled")
            if (s.initialCount != s.cardIds.size + s.exclusions.size) add("initialCount != ids + exclusions")
            if (s.cursor !in 0..s.cardIds.size) add("cursor out of range")
            when (s.lifecycle) {
                SessionLifecycle.ACTIVE -> if (s.cursor >= s.cardIds.size) add("ACTIVE without a current card")
                SessionLifecycle.COMPLETED -> if (s.cursor != s.cardIds.size) add("COMPLETED before the last card")
            }
            if (s.results.size != s.cursor || s.results.keys != s.cardIds.take(s.cursor).toSet()) {
                add("results do not match the classified ids")
            }
            if (!records.keys.containsAll(s.results.keys)) add("session result without a record")
        }
        val pending = pendingAnswer
        if (pending != null && (s == null || s.lastClassifiedCardId != pending || s.results[pending] != LearningStatus.REVIEW)) {
            add("pending answer is not the last REVIEW of the session")
        }
    }

    companion object {
        val EMPTY = LearningState()
    }
}

/** [revision] increases on every committed change, including Undo and Reset. */
data class VersionedLearning(val revision: Long, val state: LearningState)
