package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CommandEnvelope
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.domain.policy.CatalogSessionPolicy
import com.koreansignswipe.domain.policy.SelectionPolicy
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.IdGenerator
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.LocalDateProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The single command path (design 5.2). Commands run one at a time; each valid command gets its id,
 * expected revision, processing time and new session id fixed once in a [CommandEnvelope]. Retry
 * commits that same envelope, so nothing is re-sampled or re-selected.
 */
class ExecuteLearningCommand(
    private val store: LearningStore,
    private val catalog: CatalogPort,
    private val clock: EpochClock,
    private val ids: IdGenerator,
    /** The local day a choice counts for, fixed with the processing time (STK-07). */
    private val dates: LocalDateProvider = LocalDateProvider.UTC,
) {
    private val serial = Mutex()

    suspend fun execute(command: LearningCommand): CommandResult = serial.withLock {
        when (val current = readCurrent()) {
            is Current.Unreadable -> current.result
            is Current.Readable -> compute(command, current.learning, clock.nowMs())
        }
    }

    /** Selects the cards from the catalog and current records at one fixed time, then starts. */
    suspend fun startSession(request: SessionRequest, replaceActive: Boolean = false): CommandResult = serial.withLock {
        when (val current = readCurrent()) {
            is Current.Unreadable -> current.result
            is Current.Readable -> when (val cards = catalog.readCards()) {
                is CatalogResult.Unavailable -> CommandResult.CatalogUnavailable(cards.reason)
                is CatalogResult.Loaded -> {
                    val at = clock.nowMs()
                    val selected = SelectionPolicy.select(cards.catalog.cards, current.learning.state.records, request, at)
                    compute(LearningCommand.StartSession(request, selected, replaceActive), current.learning, at)
                }
            }
        }
    }

    suspend fun retry(envelope: CommandEnvelope): CommandResult = serial.withLock { commit(envelope) }

    /** Only a changed session is committed. Reopening a screen or changing locale otherwise writes nothing. */
    suspend fun reconcileCatalog(): CommandResult? = serial.withLock {
        when (val current = readCurrent()) {
            is Current.Unreadable -> current.result
            is Current.Readable -> when (val loaded = catalog.readCards()) {
                is CatalogResult.Unavailable -> CommandResult.CatalogUnavailable(loaded.reason)
                is CatalogResult.Loaded -> {
                    val available = loaded.catalog.cards.mapTo(HashSet()) { it.id }
                    if (CatalogSessionPolicy.reconcile(current.learning.state, available) == current.learning.state) null
                    else compute(LearningCommand.ReconcileCatalog(available), current.learning, clock.nowMs())
                }
            }
        }
    }

    /**
     * "Reset progress" confirmed by the learner. Readable learning goes through the ResetLearning command
     * (receipt, revision, Retry). Unreadable learning is the one case the store may replace (ER-05); its
     * result carries a synthetic envelope so the Undo token expires, and a failure is retried by resetting again.
     */
    suspend fun reset(): CommandResult = serial.withLock {
        when (val current = readCurrent()) {
            is Current.Readable -> compute(LearningCommand.ResetLearning, current.learning, clock.nowMs())
            is Current.Unreadable -> when (val replaced = store.replaceUnreadable()) {
                is CommitLearningResult.Applied -> CommandResult.Applied(replaced.current, CommandEnvelope(
                    LearningChange(ids.next(), replaced.current.revision - 1, LearningCommand.ResetLearning, clock.nowMs(), replaced.current.state),
                    null, UndoEffect.Expire))
                is CommitLearningResult.Failed -> CommandResult.Unavailable(replaced.reason)
                is CommitLearningResult.Conflict, is CommitLearningResult.AlreadyApplied -> // readable again meanwhile
                    compute(LearningCommand.ResetLearning, (store.read() as? ReadLearningResult.Loaded)?.learning ?: return@withLock current.result,
                        clock.nowMs())
            }
        }
    }

    private suspend fun compute(command: LearningCommand, current: VersionedLearning, at: Long): CommandResult {
        if (isStale(command, current)) return CommandResult.Rejected(RejectionReason.INVALID_UNDO, current)
        val commandId = ids.next()
        val newSessionId = if (command is LearningCommand.StartSession) SessionId(ids.next()) else null
        return when (val transition = LearningReducer.reduce(current.state, command, at, newSessionId, dates.dateOf(at))) {
            is TransitionResult.Rejected -> CommandResult.Rejected(transition.reason, current)
            is TransitionResult.Applied -> commit(CommandEnvelope(
                LearningChange(commandId, current.revision, command, at, transition.next), newSessionId, transition.undo))
        }
    }

    /** Undo and "I didn't know" restore a snapshot; one taken before a later saved change would erase it. */
    private fun isStale(command: LearningCommand, current: VersionedLearning): Boolean {
        val token = when (command) {
            is LearningCommand.Undo -> command.token
            is LearningCommand.CorrectKnownToReview -> command.token
            else -> return false
        }
        return token.savedRevision != null && token.savedRevision != current.revision
    }

    private suspend fun commit(envelope: CommandEnvelope): CommandResult = when (val result = store.commit(envelope.change)) {
        is CommitLearningResult.Applied -> CommandResult.Applied(result.current, envelope)
        is CommitLearningResult.AlreadyApplied -> CommandResult.AlreadyApplied(result.current, envelope)
        is CommitLearningResult.Conflict -> CommandResult.Conflict(result.current)
        is CommitLearningResult.Failed -> CommandResult.Failed(result.reason, envelope)
    }

    private suspend fun readCurrent(): Current = when (val read = store.read()) {
        is ReadLearningResult.Loaded -> Current.Readable(read.learning)
        is ReadLearningResult.Unavailable -> Current.Unreadable(CommandResult.Unavailable(read.reason))
    }

    private sealed interface Current {
        data class Readable(val learning: VersionedLearning) : Current
        data class Unreadable(val result: CommandResult) : Current
    }
}
