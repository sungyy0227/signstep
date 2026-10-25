package com.koreansignswipe.data.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.SequenceIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/** DB-16: real Room, real threads. Racing commits keep atomicity, revisions and exactly-once receipts. */
@RunWith(AndroidJUnit4::class)
class ConcurrentWriteTest {
    private val databases = TestDatabases("race")

    @After fun tearDown() = databases.closeAll()

    @Test fun sameRevisionRaceAppliesExactlyOne() = runBlocking { // DB-07
        repeat(20) { round ->
            val (_, db) = databases.fresh()
            val store = RoomLearningStore(db)
            store.commit(Scenario.start)
            val racers = (0 until 8).map { i ->
                Scenario.classify("r$round-$i", 1L, Scenario.started, Scenario.g01, if (i % 2 == 0) LearningStatus.KNOWN else LearningStatus.REVIEW)
            }
            val results = racers.map { async(Dispatchers.IO) { store.commit(it) } }.awaitAll()
            assertEquals("round $round", 1, results.count { it is CommitLearningResult.Applied })
            assertEquals("round $round", 7, results.count { it is CommitLearningResult.Conflict })
            val saved = (store.read() as ReadLearningResult.Loaded).learning
            assertEquals(2L, saved.revision)
            assertEquals(1, db.learningDao().history().size)
            assertEquals(2, db.learningDao().receiptCount())
        }
    }

    @Test fun sameCommandRaceCommitsOnce() = runBlocking { // DB-04
        repeat(20) { round ->
            val (_, db) = databases.fresh()
            val store = RoomLearningStore(db)
            store.commit(Scenario.start)
            val change = Scenario.classify("same-$round", 1L, Scenario.started, Scenario.g01, LearningStatus.REVIEW)
            val results = (0 until 8).map { async(Dispatchers.IO) { store.commit(change) } }.awaitAll()
            assertEquals(1, results.count { it is CommitLearningResult.Applied })
            assertEquals(7, results.count { it is CommitLearningResult.AlreadyApplied })
            assertEquals(1, db.learningDao().history().size)
        }
    }

    @Test fun twoCommandPathsInterleaveWithoutBreakingInvariants() = runBlocking { // DB-16
        val (_, db) = databases.fresh()
        val store = RoomLearningStore(db)
        val paths = listOf("a", "b").map { ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(5_000L), SequenceIds(it)) }
        val applied = paths.mapIndexed { index, path ->
            async(Dispatchers.IO) {
                val random = Random(index)
                var count = 0
                repeat(120) {
                    val state = (store.read() as ReadLearningResult.Loaded).learning.state
                    val session = state.session
                    val result = when {
                        session == null || session.lifecycle == SessionLifecycle.COMPLETED ->
                            path.startSession(SessionRequest.NewInCategory(FixtureCards.FOOD), replaceActive = true)
                        state.pendingAnswer != null -> path.execute(LearningCommand.AcknowledgeAnswer(session.id, state.pendingAnswer!!))
                        else -> path.execute(LearningCommand.Classify(session.id, session.cardIds[session.cursor],
                            if (random.nextBoolean()) LearningStatus.KNOWN else LearningStatus.REVIEW))
                    }
                    if (result is CommandResult.Applied) count++
                    val now = (store.read() as ReadLearningResult.Loaded).learning.state
                    assertTrue(now.invariantViolations().toString(), now.invariantViolations().isEmpty())
                }
                count
            }
        }.awaitAll().sum()
        val saved = (store.read() as ReadLearningResult.Loaded).learning
        assertEquals("every applied command moved the revision by exactly one", applied.toLong(), saved.revision)
        assertEquals("history rows are exactly the saved history", saved.state.history.size, db.learningDao().history().size)
    }
}
