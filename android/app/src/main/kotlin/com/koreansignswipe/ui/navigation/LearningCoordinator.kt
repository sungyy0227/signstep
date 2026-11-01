package com.koreansignswipe.ui.navigation

import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CommandEnvelope
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.RejectionReason
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.domain.model.UndoToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Process-memory owner of the Undo token and the failed command (design 5.3, 6.1). Neither is saved,
 * so they survive recreation in the same process and vanish with process death. Screens submit
 * through here; results are tracked in submission order.
 */
class LearningCoordinator(private val executor: ExecuteLearningCommand) {
    private val lock = Mutex()
    private val token = MutableStateFlow<UndoToken?>(null)
    private val failed = MutableStateFlow<CommandEnvelope?>(null)

    val undoToken: StateFlow<UndoToken?> = token.asStateFlow()

    /** The command whose commit failed; Retry re-sends exactly this envelope. */
    val failedEnvelope: StateFlow<CommandEnvelope?> = failed.asStateFlow()

    suspend fun submit(command: LearningCommand): CommandResult = lock.withLock { track(executor.execute(command)) }

    suspend fun startSession(request: SessionRequest, replaceActive: Boolean = false): CommandResult =
        lock.withLock { track(executor.startSession(request, replaceActive)) }

    suspend fun reconcileCatalog(): CommandResult? = lock.withLock { executor.reconcileCatalog()?.let(::track) }

    /** Null when there is nothing to undo. */
    suspend fun undoLast(): CommandResult? = lock.withLock {
        token.value?.let { track(executor.execute(LearningCommand.Undo(it))) }
    }

    /** "I didn't know" after the I know it button; null unless [cardId] is the choice the token can undo. */
    suspend fun correctToReview(cardId: CardId): CommandResult? = lock.withLock {
        token.value?.takeIf { it.classifiedCardId == cardId }?.let { track(executor.execute(LearningCommand.CorrectKnownToReview(it, cardId))) }
    }

    suspend fun reset(): CommandResult = lock.withLock { track(executor.reset()) }

    /** Null when no failed command is waiting. */
    suspend fun retryFailed(): CommandResult? = lock.withLock {
        failed.value?.let { track(executor.retry(it)) }
    }

    /** Drops the failed command without treating it as done. */
    fun cancelFailure() {
        failed.value = null
    }

    /** Leaving the session summary ends the Undo window. */
    fun expireUndo() {
        token.value = null
    }

    private fun track(result: CommandResult): CommandResult {
        when (result) {
            is CommandResult.Applied -> settle(result.envelope, result.current.revision)
            is CommandResult.AlreadyApplied -> settle(result.envelope, result.current.revision)
            is CommandResult.Conflict -> {
                failed.value = null
                token.value = null // a newer state exists; an old snapshot must not overwrite it
            }
            is CommandResult.Rejected -> if (result.reason == RejectionReason.INVALID_UNDO) token.value = null
            is CommandResult.Failed -> failed.value = result.envelope
            is CommandResult.Unavailable, is CommandResult.CatalogUnavailable -> Unit
        }
        return result
    }

    /** The token follows the saved [revision]: a commit from anywhere else makes it stale (UND-12). */
    private fun settle(envelope: CommandEnvelope, revision: Long) {
        failed.value = null
        when (val effect = envelope.undoEffect) {
            is UndoEffect.Issue -> token.value = effect.token(envelope.commandId, revision)
            UndoEffect.Keep -> token.value = token.value?.copy(savedRevision = revision)
            UndoEffect.Expire -> token.value = null
        }
    }
}
