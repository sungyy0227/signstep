package com.koreansignswipe.domain.model

/** Result of executing one learning command through the store. */
sealed interface CommandResult {
    /** Committed now. [envelope] carries the Undo effect and the command id for a new token. */
    data class Applied(val current: VersionedLearning, val envelope: CommandEnvelope) : CommandResult

    /** A lost response was retried; the latest state is returned and nothing is applied twice. */
    data class AlreadyApplied(val current: VersionedLearning, val envelope: CommandEnvelope) : CommandResult

    data class Conflict(val current: VersionedLearning) : CommandResult

    /** The reducer refused the command; state is unchanged. */
    data class Rejected(val reason: RejectionReason, val current: VersionedLearning) : CommandResult

    /** The commit failed; [envelope] is retried as-is. */
    data class Failed(val reason: StoreFailure, val envelope: CommandEnvelope) : CommandResult

    /** Learning could not be read, so no command was computed. */
    data class Unavailable(val reason: StoreFailure) : CommandResult

    /** A new session could not be selected because the bundled catalog is unreadable. */
    data class CatalogUnavailable(val reason: CatalogFailure) : CommandResult
}
