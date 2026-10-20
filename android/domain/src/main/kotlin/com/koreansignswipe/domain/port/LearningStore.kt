package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.ReadLearningResult
import kotlinx.coroutines.flow.Flow

/** Single source of truth for learning. A commit is atomic: receipt, revision check and state in one unit. */
interface LearningStore {
    suspend fun read(): ReadLearningResult
    fun observe(): Flow<ReadLearningResult>
    suspend fun commit(change: LearningChange): CommitLearningResult
}
