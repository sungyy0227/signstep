package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CommandEnvelope
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.domain.policy.SelectionPolicy
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.IdGenerator
import com.koreansignswipe.domain.port.LearningStore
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

    private suspend fun compute(command: LearningCommand, current: VersionedLearning, at: Long): CommandResult {
        val commandId = ids.next()
        val newSessionId = if (command is LearningCommand.StartSession) SessionId(ids.next()) else null
        return when (val transition = LearningReducer.reduce(current.state, command, at, newSessionId)) {
            is TransitionResult.Rejected -> CommandResult.Rejected(transition.reason, current)
            is TransitionResult.Applied -> commit(CommandEnvelope(
                LearningChange(commandId, current.revision, command, at, transition.next), newSessionId, transition.undo))
        }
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
