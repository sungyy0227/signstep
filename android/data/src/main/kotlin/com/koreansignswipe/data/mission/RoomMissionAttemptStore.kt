package com.koreansignswipe.data.mission

import androidx.room.withTransaction
import com.koreansignswipe.data.storage.MissionAttemptEntity
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.MissionAttemptStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

class RoomMissionAttemptStore(private val db: SignSwipeDatabase) : MissionAttemptStore {
    override suspend fun generation() = db.missionDao().generation()

    override fun observeGeneration(): Flow<Long> = db.missionDao().observeGeneration()

    override suspend fun commitOnce(
        attempt: MissionAttempt,
        expectedGeneration: Long,
    ): MissionCommit =
        try {
            db.withTransaction {
                val dao = db.missionDao()
                if (dao.generation() != expectedGeneration)
                    return@withTransaction MissionCommit.STALE
                val e = attempt.evaluation
                if (
                    e.verdict == MissionVerdict.INSUFFICIENT ||
                        !LocalDateKey.isValid(attempt.localDate.value)
                )
                    return@withTransaction MissionCommit.FAILED
                val row =
                    MissionAttemptEntity(
                        e.attemptId,
                        e.missionId,
                        attempt.missionVersion,
                        e.verdict.name,
                        e.reason.name,
                        e.policyVersion,
                        e.modelVersion,
                        attempt.completedAt,
                        attempt.localDate.value,
                    )
                val existing = dao.find(e.attemptId)
                if (existing != null)
                    return@withTransaction if (existing == row) MissionCommit.ALREADY_SAVED
                    else MissionCommit.FAILED
                dao.insert(row)
                MissionCommit.SAVED
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            MissionCommit.FAILED
        }
}
