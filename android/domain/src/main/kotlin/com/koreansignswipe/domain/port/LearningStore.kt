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

    /**
     * The learner's confirmed "Reset progress" while saved learning cannot be read (ER-05): writes the
     * empty state at the next revision and drops the history. Readable learning is never replaced this
     * way (Conflict with the current state; use the ResetLearning command). A file that cannot be opened
     * at all stays untouched and the reset fails.
     */
    suspend fun replaceUnreadable(): CommitLearningResult
}
