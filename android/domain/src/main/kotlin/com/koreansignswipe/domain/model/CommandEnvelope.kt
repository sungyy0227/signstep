package com.koreansignswipe.domain.model

/**
 * Frozen input of one command execution: id, expected revision, processing time, new session id,
 * computed change and Undo effect. Retry reuses it instead of recomputing any of them.
 */
data class CommandEnvelope(
    val change: LearningChange,
    val newSessionId: SessionId?,
    val undoEffect: UndoEffect,
) {
    val commandId: String get() = change.commandId
    val expectedRevision: Long get() = change.expectedRevision
    val processedAtMs: Long get() = change.processedAtMs
    val command: LearningCommand get() = change.command
}
