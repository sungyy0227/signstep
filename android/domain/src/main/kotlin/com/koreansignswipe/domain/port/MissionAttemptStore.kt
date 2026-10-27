package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.*
import kotlinx.coroutines.flow.Flow

interface MissionAttemptStore {
    suspend fun generation(): Long

    fun observeGeneration(): Flow<Long>

    suspend fun commitOnce(attempt: MissionAttempt, expectedGeneration: Long): MissionCommit
}
