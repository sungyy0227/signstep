package com.koreansignswipe.domain.model

/** One immutable commit request. A Retry submits the same instance; nothing is re-sampled. */
data class LearningChange(
    val commandId: String,
    val expectedRevision: Long,
    val command: LearningCommand,
    val processedAtMs: Long,
    val nextState: LearningState,
)
