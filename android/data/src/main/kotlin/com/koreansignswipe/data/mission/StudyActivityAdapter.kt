package com.koreansignswipe.data.mission

import androidx.room.withTransaction
import com.koreansignswipe.data.storage.RoomLearningStore
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.StudyActivityPort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class StudyActivityAdapter(private val db: SignSwipeDatabase) : StudyActivityPort {
    override fun observeDays(): Flow<Map<LocalDateKey, Int>?> =
        db.invalidationTracker
            .createFlow("learning_state", "study_history", "mission_attempts")
            .map {
                db.withTransaction {
                    val learning =
                        (RoomLearningStore(db).read() as? ReadLearningResult.Loaded)
                            ?.learning
                            ?.state ?: return@withTransaction null
                    val days = learning.studyDays.toMutableMap()
                    db.missionDao()
                        .all()
                        .filter { it.verdict == "MATCH" || it.verdict == "NO_MATCH" }
                        .forEach { row ->
                            require(LocalDateKey.isValid(row.localDate))
                            val day = LocalDateKey(row.localDate)
                            days[day] = (days[day] ?: 0) + 1
                        }
                    days.toMap()
                }
            }
            .catch { emit(null) }
}
