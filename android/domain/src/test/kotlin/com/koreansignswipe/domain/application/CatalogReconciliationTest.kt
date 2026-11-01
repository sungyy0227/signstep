package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.policy.CatalogSessionPolicy
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.fixtures.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CatalogReconciliationTest {
    private val first = CardId("g01")
    private val removed = CardId("retired")
    private val session = SessionId("old")
    private fun oldPending(): LearningState {
        val started = (LearningReducer.reduce(LearningState.EMPTY, LearningCommand.StartSession(
            SessionRequest.NewInCategory(FixtureCards.FOOD), listOf(removed, first)), 1L, session) as TransitionResult.Applied).next
        return (LearningReducer.reduce(started, LearningCommand.Classify(session, removed, LearningStatus.REVIEW), 2L, null)
            as TransitionResult.Applied).next
    }

    @Test fun repairIsIdempotentAndKeepsHistoryThroughLostResponseRetry() = runBlocking {
        val old = oldPending()
        val store = InMemoryLearningStore(VersionedLearning(5L, old))
        val executor = ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(3L), SequenceIds())
        store.loseNextResponse = true
        val lost = executor.reconcileCatalog() as CommandResult.Failed
        assertEquals(1, store.commits)
        assertTrue(executor.retry(lost.envelope) is CommandResult.AlreadyApplied)
        assertNull(executor.reconcileCatalog())
        assertEquals(1, store.commits)
        assertEquals(old.records, store.snapshot.state.records)
        assertEquals(old.history, store.snapshot.state.history)
        assertEquals(old.studyDays, store.snapshot.state.studyDays)
        assertEquals(2, store.snapshot.state.session?.initialCount)
        assertTrue(store.snapshot.state.invariantViolations().isEmpty())
    }

    @Test fun unreadableCatalogNeverTreatsEverySessionCardAsRemoved() = runBlocking {
        val old = oldPending()
        val store = InMemoryLearningStore(VersionedLearning(5L, old))
        val executor = ExecuteLearningCommand(store, FixtureCatalog(CatalogFailure.MALFORMED), FixedClock(3L), SequenceIds())
        assertEquals(CommandResult.CatalogUnavailable(CatalogFailure.MALFORMED), executor.reconcileCatalog())
        assertEquals(old, store.snapshot.state)
        assertEquals(0, store.commits)
    }

    @Test fun repairKeepsExistingImageExclusionsAndDoesNotRepeatRemovedExclusions() {
        val old = oldPending()
        val once = CatalogSessionPolicy.reconcile(old, setOf(first))
        assertEquals(once, CatalogSessionPolicy.reconcile(once, setOf(first)))
        val current = requireNotNull(once.session)
        val skipped = (LearningReducer.reduce(once, LearningCommand.SkipImage(current.id, first), 3L, null) as TransitionResult.Applied).next
        assertEquals(listOf(Exclusion(removed, ExclusionReason.CONTENT_REMOVED), Exclusion(first, ExclusionReason.IMAGE_UNAVAILABLE)), skipped.session?.exclusions)
        assertEquals(SessionLifecycle.COMPLETED, skipped.session?.lifecycle)
        assertTrue(skipped.invariantViolations().isEmpty())
        assertEquals(skipped, CatalogSessionPolicy.reconcile(skipped, emptySet()))
    }
}
