package com.koreansignswipe.domain.model

/** Exact intervals: 24 h and 168 h of epoch time, never "tomorrow" on a local calendar. */
enum class LearningStatus(val intervalMs: Long) {
    KNOWN(604_800_000L),
    REVIEW(86_400_000L),
}

/** The single latest choice for a card. */
data class LearningRecord(
    val cardId: CardId,
    val status: LearningStatus,
    val lastClassifiedAtMs: Long,
    val nextReviewAtMs: Long,
) {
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
) {
    /** Contradictions that must be treated as a read failure, never repaired into an empty state. */
    fun invariantViolations(): List<String> = buildList {
        records.forEach { (key, record) -> if (key != record.cardId) add("record key $key holds ${record.cardId}") }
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
