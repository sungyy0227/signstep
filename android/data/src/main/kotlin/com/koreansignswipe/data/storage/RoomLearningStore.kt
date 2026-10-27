package com.koreansignswipe.data.storage

import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.StudyHistoryEntry
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The learning aggregate in one row plus its study_history rows. A commit is one Room transaction: read
 * current → receipt → revision → invariants → state with revision + 1 → history rows → receipt → prune.
 * Any failure rolls all of it back, and only committed states reach [observe] (Room re-queries after a
 * successful transaction; every commit rewrites the state row).
 */
class RoomLearningStore(
    private val database: SignSwipeDatabase,
    private val dao: LearningDao = database.learningDao(),
) : LearningStore {
    override suspend fun read(): ReadLearningResult = protect(ReadLearningResult::Unavailable) { readConsistent() }

    override fun observe(): Flow<ReadLearningResult> = dao.observeState()
        .map { readConsistent() }
        .catch { error -> emit(ReadLearningResult.Unavailable(storeFailureOf(error))) }
        .distinctUntilChanged()

    override suspend fun commit(change: LearningChange): CommitLearningResult =
        protect(CommitLearningResult::Failed) { database.withTransaction { commitInTransaction(change) } }

    /**
     * Only an undecodable row (bad payload, unsupported payload version, contradiction, broken history) is
     * replaced, in one transaction. A file Room cannot open fails here and stays on disk untouched.
     */
    override suspend fun replaceUnreadable(): CommitLearningResult = protect(CommitLearningResult::Failed) {
        database.withTransaction {
            val row = dao.state()
            when (val read = decode(row, dao.history())) {
                is ReadLearningResult.Loaded -> CommitLearningResult.Conflict(read.learning)
                is ReadLearningResult.Unavailable -> {
                    val next = VersionedLearning((row?.revision ?: 0L) + 1, LearningState.EMPTY)
                    dao.writeState(LearningStateEntity(revision = next.revision, schemaVersion = LearningStateCodec.PAYLOAD_SCHEMA_VERSION,
                        payloadJson = LearningStateCodec.encode(next.state)))
                    dao.deleteHistoryFrom(0)
                    database.missionDao().reset()
                    CommitLearningResult.Applied(next)
                }
            }
        }
    }

    private suspend fun commitInTransaction(change: LearningChange): CommitLearningResult {
        val current = when (val read = decode(dao.state(), dao.history())) {
            is ReadLearningResult.Loaded -> read.learning
            is ReadLearningResult.Unavailable -> return CommitLearningResult.Failed(read.reason) // never overwrite damage
        }
        val digest = LearningStateCodec.digest(change)
        dao.receipt(change.commandId)?.let { receipt ->
            return if (receipt.requestDigest == digest) CommitLearningResult.AlreadyApplied(current)
            else CommitLearningResult.Failed(StoreFailure.COMMAND_ID_REUSED)
        }
        if (change.expectedRevision != current.revision) return CommitLearningResult.Conflict(current)
        if (change.nextState.invariantViolations().isNotEmpty()) return CommitLearningResult.Failed(StoreFailure.INVARIANT_VIOLATION)
        val next = VersionedLearning(current.revision + 1, change.nextState)
        dao.writeState(LearningStateEntity(revision = next.revision, schemaVersion = LearningStateCodec.PAYLOAD_SCHEMA_VERSION,
            payloadJson = LearningStateCodec.encode(next.state)))
        writeHistory(current.state.history, next.state.history)
        if (change.command == com.koreansignswipe.domain.model.LearningCommand.ResetLearning) database.missionDao().reset()
        dao.insertReceipt(CommandReceiptEntity(change.commandId, digest, next.revision))
        dao.pruneReceipts(RECEIPT_LIMIT)
        return CommitLearningResult.Applied(next)
    }

    /** Appends new rows; Undo and Reset shorten the list, so rows past the shared prefix are replaced. */
    private suspend fun writeHistory(saved: List<StudyHistoryEntry>, next: List<StudyHistoryEntry>) {
        val kept = saved.zip(next).takeWhile { (a, b) -> a == b }.size
        if (kept < saved.size) dao.deleteHistoryFrom(kept)
        if (kept < next.size) dao.insertHistory(LearningStateCodec.historyRows(next, from = kept))
    }

    private suspend fun readConsistent(): ReadLearningResult = database.withTransaction { decode(dao.state(), dao.history()) }

    /** No row (and no history) is the genuine first install; anything that does not decode is damage. */
    private fun decode(row: LearningStateEntity?, rows: List<StudyHistoryEntity>): ReadLearningResult {
        val history = LearningStateCodec.historyOf(rows) ?: return ReadLearningResult.Unavailable(StoreFailure.CORRUPTED)
        if (row == null) {
            return if (history.isEmpty()) ReadLearningResult.Loaded(VersionedLearning(0L, LearningState.EMPTY))
            else ReadLearningResult.Unavailable(StoreFailure.CORRUPTED)
        }
        return when (val decoded = LearningStateCodec.decode(row.payloadJson, row.schemaVersion, history)) {
            is DecodeResult.Decoded -> ReadLearningResult.Loaded(VersionedLearning(row.revision, decoded.state))
            is DecodeResult.Failed -> ReadLearningResult.Unavailable(decoded.reason)
        }
    }

    companion object {
        const val RECEIPT_LIMIT = 200
    }
}

/** Maps storage exceptions to failure codes; cancellation and unrelated programming errors propagate. */
internal suspend fun <T> protect(failed: (StoreFailure) -> T, block: suspend () -> T): T = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: SQLiteException) {
    failed(storeFailureOf(error))
} catch (error: IllegalStateException) {
    if (isSchemaMismatch(error)) failed(StoreFailure.UNSUPPORTED_SCHEMA) else throw error
}

internal fun storeFailureOf(error: Throwable): StoreFailure = when {
    generateSequence(error) { it.cause }.any { it is SQLiteDatabaseCorruptException } -> StoreFailure.CORRUPTED
    error is IllegalStateException && isSchemaMismatch(error) -> StoreFailure.UNSUPPORTED_SCHEMA
    error is SQLiteException -> StoreFailure.IO
    else -> throw error
}

/** Room refuses a file whose version has no migration path, or whose schema does not match v1. */
private fun isSchemaMismatch(error: IllegalStateException): Boolean {
    val message = error.message.orEmpty()
    return message.contains("migration", ignoreCase = true) || message.contains("verify the data integrity", ignoreCase = true)
}
