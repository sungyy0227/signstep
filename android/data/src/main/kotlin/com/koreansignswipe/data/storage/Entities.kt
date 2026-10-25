package com.koreansignswipe.data.storage

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** The whole learning aggregate (records + session + pending answer) as one row, written atomically. */
@Entity(tableName = "learning_state")
data class LearningStateEntity(
    @PrimaryKey val singletonId: Int = SINGLETON_ID,
    val revision: Long,
    /** Payload format version, independent of the Room database version. */
    val schemaVersion: Int,
    val payloadJson: String,
)

/** Learner preferences; Reset never touches this table. App language is owned by the platform. */
@Entity(tableName = "app_preferences")
data class PreferencesEntity(
    @PrimaryKey val singletonId: Int = SINGLETON_ID,
    val onboardingComplete: Boolean,
    val selectedVoiceId: String,
    val preferencesRevision: Long,
    /** QuizGrading name; an unknown value reads as INSTANT. */
    @ColumnInfo(defaultValue = "INSTANT") val quizGrading: String = "INSTANT",
)

/** Idempotency receipt. No historical snapshot is stored, so a replay can only return the latest state. */
@Entity(tableName = "command_receipts", indices = [Index("committedRevision")])
data class CommandReceiptEntity(
    @PrimaryKey val commandId: String,
    val requestDigest: String,
    val committedRevision: Long,
)

const val SINGLETON_ID = 1

/** One answered card per row, in answer order ([position] 0, 1, 2…). Written with the aggregate in one transaction. */
@Entity(tableName = "study_history", indices = [Index("cardId")])
data class StudyHistoryEntity(
    @PrimaryKey val position: Int,
    val cardId: String,
    val method: String,
    val correct: Boolean,
    val atMs: Long,
    val fromLevel: Int,
    val toLevel: Int,
    val previousNextReviewAtMs: Long?,
    val nextReviewAtMs: Long,
)
