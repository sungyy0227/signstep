package com.koreansignswipe.data.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StudyHistoryEntry
import com.koreansignswipe.domain.model.StudyMethod
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.fixtures.FixtureCards
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** History rows live in study_history and change in the same transaction as the aggregate (P6B, AC-30). */
@RunWith(AndroidJUnit4::class)
class StudyHistoryStoreTest {
    private val databases = TestDatabases("history")
    private val s1 = SessionId("s1")
    private val g01 = CardId("g01")
    private val g02 = CardId("g02")

    @After fun tearDown() = databases.closeAll()

    private fun reduce(state: LearningState, command: LearningCommand, at: Long, id: SessionId? = null) =
        LearningReducer.reduce(state, command, at, id) as TransitionResult.Applied

    private suspend fun RoomLearningStore.loaded() = (read() as ReadLearningResult.Loaded).learning

    @Test fun classifyUndoAndResetKeepRowsInStepWithTheState() = runBlocking {
        val (_, db) = databases.fresh()
        val store = RoomLearningStore(db)
        val start = LearningCommand.StartSession(SessionRequest.NewInCategory(FixtureCards.FOOD), listOf(g01, g02))
        val started = reduce(LearningState.EMPTY, start, 1_000L, s1).next
        store.commit(LearningChange("start", 0L, start, 1_000L, started))

        val first = LearningCommand.Classify(s1, g01, LearningStatus.KNOWN)
        val afterFirst = reduce(started, first, 2_000L)
        store.commit(LearningChange("c1", 1L, first, 2_000L, afterFirst.next))
        val second = LearningCommand.Classify(s1, g02, LearningStatus.REVIEW)
        val afterSecond = reduce(afterFirst.next, second, 3_000L)
        store.commit(LearningChange("c2", 2L, second, 3_000L, afterSecond.next))
        assertEquals(listOf(
            StudyHistoryEntry(g01, StudyMethod.SWIPE, true, 2_000L, 0, 3, null, 2_000L + 604_800_000L),
            StudyHistoryEntry(g02, StudyMethod.SWIPE, false, 3_000L, 0, 1, null, 3_000L + 86_400_000L),
        ), store.loaded().state.history)
        assertEquals(2, db.learningDao().history().size)

        val undo = LearningCommand.Undo((afterSecond.undo as UndoEffect.Issue).token("c2"))
        store.commit(LearningChange("u", 3L, undo, 4_000L, reduce(afterSecond.next, undo, 4_000L).next))
        assertEquals(afterFirst.next, store.loaded().state)
        assertEquals(1, db.learningDao().history().size)

        // A stale revision writes nothing, rows included.
        val stale = store.commit(LearningChange("late", 1L, second, 5_000L, afterSecond.next))
        assertEquals(CommitLearningResult.Conflict::class, stale::class)
        assertEquals(1, db.learningDao().history().size)

        store.commit(LearningChange("reset", 4L, LearningCommand.ResetLearning, 6_000L, LearningState.EMPTY))
        assertEquals(VersionedLearning(5L, LearningState.EMPTY), store.loaded())
        assertEquals(0, db.learningDao().history().size)
        assertEquals(ReadLearningResult.Loaded(VersionedLearning(5L, LearningState.EMPTY)), store.observe().first())
    }

    @Test fun versionOneRowIsReadAsLevelsAndRewrittenOnTheNextCommit() = runBlocking { // MEM-09/10 on a real file
        val (name, db) = databases.fresh()
        val legacy = """{"pendingAnswer":null,"records":{""" +
            """"g01":{"lastClassifiedAtMs":1000,"nextReviewAtMs":86401000,"status":"REVIEW"},""" +
            """"g02":{"lastClassifiedAtMs":5,"nextReviewAtMs":604800005,"status":"KNOWN"}},"session":null}"""
        db.learningDao().writeState(LearningStateEntity(revision = 7L, schemaVersion = 1, payloadJson = legacy))
        val reopened = databases.reopen(name)
        val store = RoomLearningStore(reopened)
        val migrated = store.loaded()
        assertEquals(7L, migrated.revision)
        assertEquals(LearningRecord(g01, 1, 86_401_000L, 1_000L, 0, 0, true), migrated.state.records[g01])
        assertEquals(LearningRecord(g02, 3, 604_800_005L, 5L, 0, 0, false), migrated.state.records[g02])
        assertEquals(emptyList<StudyHistoryEntry>(), migrated.state.history)
        assertEquals("reading alone never rewrites the file", 1, reopened.learningDao().state()?.schemaVersion)

        val start = LearningCommand.StartSession(SessionRequest.Review(com.koreansignswipe.domain.model.ReviewScope.All), listOf(g01))
        val started = reduce(migrated.state, start, 90_000_000L, s1).next
        store.commit(LearningChange("start", 7L, start, 90_000_000L, started))
        val row = requireNotNull(reopened.learningDao().state())
        assertEquals(LearningStateCodec.PAYLOAD_SCHEMA_VERSION, row.schemaVersion)
        assertEquals(started, store.loaded().state)
    }
}
