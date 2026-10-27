package com.koreansignswipe.data.mission

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.data.storage.*
import com.koreansignswipe.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MissionStorageTest {
    private val databases = TestDatabases("mission")

    @After fun close() = databases.closeAll()

    private fun attempt(
        id: String = "a",
        verdict: MissionVerdict = MissionVerdict.MATCH,
        day: String = "2026-10-27",
    ) =
        MissionAttempt(
            MissionEvaluation(
                id,
                "pharmacy",
                verdict,
                if (verdict == MissionVerdict.MATCH) MissionReason.MATCHED
                else if (verdict == MissionVerdict.NO_MATCH) MissionReason.NOT_MATCHED
                else MissionReason.NOT_ENOUGH_EVIDENCE,
                "field-v1-draft",
                "jev-1.14.0",
            ),
            "missions-v1",
            1234,
            LocalDateKey(day),
        )

    @Test
    fun duplicateOnlyCountsOnceAndInsufficientNeverCounts() = runBlocking {
        val (_, db) = databases.fresh()
        val store = RoomMissionAttemptStore(db)
        val generation = store.generation()
        assertEquals(MissionCommit.SAVED, store.commitOnce(attempt(), generation))
        assertEquals(MissionCommit.ALREADY_SAVED, store.commitOnce(attempt(), generation))
        store.commitOnce(attempt("b", MissionVerdict.NO_MATCH), generation)
        store.commitOnce(attempt("c", MissionVerdict.INSUFFICIENT), generation)
        assertEquals(
            mapOf(LocalDateKey("2026-10-27") to 2),
            StudyActivityAdapter(db).observeDays().first(),
        )
        assertEquals(
            LearningState.EMPTY,
            (RoomLearningStore(db).read() as ReadLearningResult.Loaded).learning.state,
        )
    }

    @Test
    fun resetIsAtomicAndLateResultCannotResurrectDays() = runBlocking {
        val (_, db) = databases.fresh()
        val missions = RoomMissionAttemptStore(db)
        val epoch = missions.generation()
        missions.commitOnce(attempt(), epoch)
        val learning = RoomLearningStore(db)
        learning.commit(
            LearningChange("reset", 0, LearningCommand.ResetLearning, 1234, LearningState.EMPTY)
        )
        assertEquals(epoch + 1, missions.generation())
        assertEquals(MissionCommit.STALE, missions.commitOnce(attempt("late"), epoch))
        assertTrue(StudyActivityAdapter(db).observeDays().first()!!.isEmpty())
    }

    @Test
    fun combinedDaysPreserveLocalDatesAndLearningUndoDoesNotRemoveMission() = runBlocking {
        val (_, db) = databases.fresh()
        val learning = RoomLearningStore(db)
        val state = LearningState.EMPTY.copy(studyDays = mapOf(LocalDateKey("2026-10-26") to 3))
        // A normal non-reset write is sufficient to test independent aggregation.
        val command =
            LearningCommand.StartSession(
                SessionRequest.NewInCategory(CategoryId("food")),
                listOf(CardId("g01")),
            )
        learning.commit(LearningChange("seed", 0, command, 1234, state))
        val missions = RoomMissionAttemptStore(db)
        missions.commitOnce(attempt(day = "2026-10-26"), missions.generation())
        missions.commitOnce(attempt("next", day = "2026-10-27"), missions.generation())
        assertEquals(
            mapOf(LocalDateKey("2026-10-26") to 4, LocalDateKey("2026-10-27") to 1),
            StudyActivityAdapter(db).observeDays().first(),
        )
        learning.commit(LearningChange("undo-fixture", 1, command, 1235, LearningState.EMPTY))
        assertEquals(
            mapOf(LocalDateKey("2026-10-26") to 1, LocalDateKey("2026-10-27") to 1),
            StudyActivityAdapter(db).observeDays().first(),
        )
    }
}
