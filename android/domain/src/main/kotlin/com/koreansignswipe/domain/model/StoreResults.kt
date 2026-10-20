package com.koreansignswipe.domain.model

/** Error codes only; the app maps them to localized text and never shows exception messages. */
enum class StoreFailure {
    IO,
    CORRUPTED,
    UNSUPPORTED_SCHEMA,
    INVARIANT_VIOLATION,
    COMMAND_ID_REUSED,
}

/** Only a genuine first install is an empty Loaded state; damage is never turned into one. */
sealed interface ReadLearningResult {
    data class Loaded(val learning: VersionedLearning) : ReadLearningResult
    data class Unavailable(val reason: StoreFailure) : ReadLearningResult
}

sealed interface CommitLearningResult {
    data class Applied(val current: VersionedLearning) : CommitLearningResult

    /** Same command id and digest seen before: nothing written, latest (not historical) state returned. */
    data class AlreadyApplied(val current: VersionedLearning) : CommitLearningResult

    /** expectedRevision is stale; never re-applied automatically. */
    data class Conflict(val current: VersionedLearning) : CommitLearningResult

    data class Failed(val reason: StoreFailure) : CommitLearningResult
}
