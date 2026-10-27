package com.koreansignswipe.domain.model

data class FieldMission(
    val id: String,
    val version: String,
    val prompt: String,
    val korean: String,
    val meaning: String,
)

enum class MissionVerdict {
    MATCH,
    NO_MATCH,
    INSUFFICIENT,
}

enum class MissionReason {
    MATCHED,
    NOT_MATCHED,
    LOW_CONFIDENCE,
    NOT_ENOUGH_EVIDENCE,
}

data class MissionEvaluation(
    val attemptId: String,
    val missionId: String,
    val verdict: MissionVerdict,
    val reason: MissionReason,
    val policyVersion: String,
    val modelVersion: String,
)

data class MissionAttempt(
    val evaluation: MissionEvaluation,
    val missionVersion: String,
    val completedAt: Long,
    val localDate: LocalDateKey,
)

enum class MissionError {
    OFFLINE,
    TIMEOUT,
    ACCESS_REQUIRED,
    ACCESS_EXPIRED,
    RATE_LIMITED,
    IN_PROGRESS,
    INVALID_RESPONSE,
    SERVICE_UNAVAILABLE,
    BUDGET_EXHAUSTED,
    VERSION_MISMATCH,
    UNRECOVERABLE,
    INVALID_PHOTO,
    CAMERA_UNAVAILABLE,
    SAVE_FAILED,
}

sealed interface MissionEvaluationResult {
    data class Success(val evaluation: MissionEvaluation) : MissionEvaluationResult

    data class Error(
        val code: MissionError,
        val retryable: Boolean = false,
        val retryAfterSeconds: Int = 0,
    ) : MissionEvaluationResult
}

enum class MissionCommit {
    SAVED,
    ALREADY_SAVED,
    STALE,
    FAILED,
}
