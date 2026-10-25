package com.koreansignswipe.data.storage

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.fixtures.FixtureCards
import kotlinx.coroutines.CompletableDeferred

/**
 * Test-only places where a commit can be held (Phase 14). They exist only in androidTest, wrapped around
 * the real DAO and store, so production code has no switch that could be flipped from outside.
 */
enum class FaultPoint {
    /** Inside the transaction, before the state row is written. */
    BEFORE_WRITE,
    /** Inside the transaction, the state row written but not the receipt. */
    AFTER_STATE_WRITE,
    /** The transaction committed; the caller has not got the answer yet. */
    AFTER_COMMIT_BEFORE_RESPONSE,
}

/** Holds the commit at [point] until [release]; [reached] completes when it gets there. */
class Hold(val point: FaultPoint) {
    val reached = CompletableDeferred<Unit>()
    private val gate = CompletableDeferred<Unit>()
    fun release() = gate.complete(Unit)
    suspend fun pass() {
        reached.complete(Unit)
        gate.await()
    }
}

internal class HoldingDao(private val real: LearningDao, private val hold: () -> Hold?) : LearningDao by real {
    override suspend fun writeState(state: LearningStateEntity) {
        hold()?.takeIf { it.point == FaultPoint.BEFORE_WRITE }?.pass()
        real.writeState(state)
    }

    override suspend fun insertReceipt(receipt: CommandReceiptEntity) {
        hold()?.takeIf { it.point == FaultPoint.AFTER_STATE_WRITE }?.pass()
        real.insertReceipt(receipt)
    }
}

internal class HoldingStore(private val real: LearningStore, private val hold: () -> Hold?) : LearningStore by real {
    override suspend fun commit(change: LearningChange): CommitLearningResult =
        real.commit(change).also { hold()?.takeIf { it.point == FaultPoint.AFTER_COMMIT_BEFORE_RESPONSE }?.pass() }
}

/** A started Food session and its first classifications, built with the real reducer at fixed times. */
internal object Scenario {
    val session = SessionId("s1")
    val g01 = CardId("g01")
    val g02 = CardId("g02")
    private val startCommand = LearningCommand.StartSession(SessionRequest.NewInCategory(FixtureCards.FOOD), listOf(g01, g02, CardId("g03")))
    val started: LearningState = applied(LearningState.EMPTY, startCommand, session)
    val start = LearningChange("start", 0L, startCommand, 1_000L, started)

    fun classify(id: String, expectedRevision: Long, from: LearningState, card: CardId, status: LearningStatus): LearningChange {
        val command = LearningCommand.Classify(session, card, status)
        return LearningChange(id, expectedRevision, command, 2_000L, applied(from, command, null))
    }

    fun applied(from: LearningState, command: LearningCommand, newSession: SessionId?): LearningState =
        (LearningReducer.reduce(from, command, 1_000L, newSession) as TransitionResult.Applied).next
}
