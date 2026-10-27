package com.koreansignswipe.data.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "mission_attempts")
data class MissionAttemptEntity(
    @PrimaryKey val attemptId: String,
    val missionId: String,
    val missionVersion: String,
    val verdict: String,
    val reason: String,
    val policyVersion: String,
    val modelVersion: String,
    val completedAt: Long,
    val localDate: String,
)

@Entity(tableName = "mission_epoch")
data class MissionEpochEntity(@PrimaryKey val id: Int = 1, val generation: Long = 0)
