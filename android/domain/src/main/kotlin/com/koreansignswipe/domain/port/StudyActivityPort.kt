package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.ReadLearningResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface StudyActivityPort {
    fun observeDays(): Flow<Map<LocalDateKey, Int>?>
}

/** Default for old core-only fixtures; production injects the combined Room adapter. */
class LearningStudyActivity(private val learning: LearningStore) : StudyActivityPort {
    override fun observeDays() =
        learning.observe().map { (it as? ReadLearningResult.Loaded)?.learning?.state?.studyDays }
}
