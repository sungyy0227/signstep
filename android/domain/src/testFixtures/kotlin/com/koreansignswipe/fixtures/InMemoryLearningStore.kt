package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Stateful fake with the same commit semantics the Room adapter must have: receipt lookup, revision
 * check, invariant check, then state + revision + 1 + receipt as one step. Value equality of the
 * change stands in for the adapter's canonical digest.
 */
class InMemoryLearningStore(
    initial: VersionedLearning = VersionedLearning(0L, LearningState.EMPTY),
    private val receiptLimit: Int = 200,
) : LearningStore {
    private val receipts = LinkedHashMap<String, LearningChange>()
    private val published = MutableStateFlow<ReadLearningResult>(ReadLearningResult.Loaded(initial))
    private var current = initial
    private val lock = Mutex() // one commit at a time, like a database transaction

    /** Next read fails with this reason (once), without touching stored data. */
    var failNextRead: StoreFailure? = null

    /**
     * Saved learning that cannot be decoded (bad payload, unsupported version, contradiction): every read
     * and observe reports it and every commit fails without writing, until [replaceUnreadable].
     */
    var damaged: StoreFailure? = null
        set(value) {
            field = value
            published.value = value?.let { ReadLearningResult.Unavailable(it) } ?: ReadLearningResult.Loaded(current)
        }

    /** Next commit fails before writing anything (once). */
    var failNextCommit: StoreFailure? = null

    /** Next commit is written, but the caller sees a failure: a lost response. */
    var loseNextResponse: Boolean = false

    /** Number of successful writes; AlreadyApplied/Conflict/Failed do not count. */
    var commits: Int = 0
        private set

    val snapshot: VersionedLearning get() = current

    override suspend fun read(): ReadLearningResult {
        failNextRead?.let { failNextRead = null; return ReadLearningResult.Unavailable(it) }
        damaged?.let { return ReadLearningResult.Unavailable(it) }
        return ReadLearningResult.Loaded(current)
    }

    override suspend fun replaceUnreadable(): CommitLearningResult = lock.withLock {
        failNextCommit?.let { failNextCommit = null; return@withLock CommitLearningResult.Failed(it) }
        if (damaged == null) return@withLock CommitLearningResult.Conflict(current)
        current = VersionedLearning(current.revision + 1, LearningState.EMPTY)
        commits++
        damaged = null
        CommitLearningResult.Applied(current)
    }

    override fun observe(): Flow<ReadLearningResult> = published.asStateFlow()

    override suspend fun commit(change: LearningChange): CommitLearningResult = lock.withLock { commitLocked(change) }

    private fun commitLocked(change: LearningChange): CommitLearningResult {
        failNextCommit?.let { failNextCommit = null; return CommitLearningResult.Failed(it) }
        damaged?.let { return CommitLearningResult.Failed(it) } // never overwrite damage
        receipts[change.commandId]?.let { seen ->
            return if (seen == change) CommitLearningResult.AlreadyApplied(current)
            else CommitLearningResult.Failed(StoreFailure.COMMAND_ID_REUSED)
        }
        if (change.expectedRevision != current.revision) return CommitLearningResult.Conflict(current)
        if (change.nextState.invariantViolations().isNotEmpty()) {
            return CommitLearningResult.Failed(StoreFailure.INVARIANT_VIOLATION)
        }
        current = VersionedLearning(current.revision + 1, change.nextState)
        receipts[change.commandId] = change
        while (receipts.size > receiptLimit) receipts.remove(receipts.keys.first())
        commits++
        published.value = ReadLearningResult.Loaded(current)
        if (loseNextResponse) {
            loseNextResponse = false
            return CommitLearningResult.Failed(StoreFailure.IO)
        }
        return CommitLearningResult.Applied(current)
    }
}
