package com.koreansignswipe.data.storage

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.Exclusion
import com.koreansignswipe.domain.model.ExclusionReason
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.Session
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.StudyHistoryEntry
import com.koreansignswipe.domain.model.StudyMethod
import com.koreansignswipe.domain.model.UndoToken
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningStateCodecTest {
    private val g01 = CardId("g01")
    private val g02 = CardId("g02")
    private val g03 = CardId("g03")
    private val records = listOf(
        LearningRecord(g02, 4, 1_209_600_005L, 5L, 3, 1, true),
        LearningRecord(g01, 1, 86_401_000L, 1_000L, 0, 1, true),
    )
    private val history = listOf(
        StudyHistoryEntry(g01, StudyMethod.SWIPE, false, 1_000L, 0, 1, null, 86_401_000L),
        StudyHistoryEntry(g02, StudyMethod.QUIZ, true, 5L, 3, 4, 4L, 1_209_600_005L),
    )
    private fun session(origin: SessionRequest) = Session(
        id = SessionId("s1"), origin = origin, cardIds = listOf(g01, g02), cursor = 1, initialCount = 3,
        exclusions = listOf(Exclusion(g03, ExclusionReason.IMAGE_UNAVAILABLE)), results = mapOf(g01 to REVIEW),
        lifecycle = SessionLifecycle.ACTIVE, startedAtMs = 900L,
    )
    private val state = LearningState(records.associateBy { it.cardId }, session(SessionRequest.NewInCategory(CategoryId("food"))), g01, history)

    /** The payload never holds history; the store passes the study_history rows alongside it. */
    private fun decoded(payload: String, rows: List<StudyHistoryEntry> = history) =
        (LearningStateCodec.decode(payload, LearningStateCodec.PAYLOAD_SCHEMA_VERSION, rows) as? DecodeResult.Decoded)?.state
            ?: error("must decode: ${LearningStateCodec.decode(payload, LearningStateCodec.PAYLOAD_SCHEMA_VERSION, rows)}")

    @Test fun roundTripKeepsEveryFieldForEveryOrigin() {
        listOf(
            SessionRequest.NewInCategory(CategoryId("food")),
            SessionRequest.Browse(CategoryId("shops"), 0),
            SessionRequest.Review(ReviewScope.All),
            SessionRequest.Review(ReviewScope.Session(SessionId("s0"), listOf(g02, g01))),
        ).forEach { origin ->
            val original = state.copy(session = session(origin))
            assertEquals(origin.toString(), original, decoded(LearningStateCodec.encode(original)))
        }
        assertEquals(LearningState.EMPTY, decoded(LearningStateCodec.encode(LearningState.EMPTY), emptyList()))
        assertTrue("history stays out of the payload", !JSONObject(LearningStateCodec.encode(state)).has("history"))
        assertEquals(2, LearningStateCodec.PAYLOAD_SCHEMA_VERSION)
        val completed = state.copy(session = session(SessionRequest.Browse(CategoryId("food"), 0))
            .copy(cardIds = listOf(g01), cursor = 1, initialCount = 2, lifecycle = SessionLifecycle.COMPLETED))
        assertEquals(completed, decoded(LearningStateCodec.encode(completed)))
    }

    @Test fun encodingIsCanonicalRegardlessOfMapOrder() {
        val reordered = state.copy(records = records.reversed().associateBy { it.cardId })
        assertEquals(LearningStateCodec.encode(state), LearningStateCodec.encode(reordered))
        val encoded = LearningStateCodec.encode(state)
        assertTrue("records are sorted by card id", encoded.indexOf("\"g01\"") < encoded.indexOf("\"g02\""))
        JSONObject(encoded) // valid JSON
    }

    @Test fun digestIsStableAndCoversEveryInput() {
        val command = LearningCommand.Classify(SessionId("s1"), g01, REVIEW)
        val change = LearningChange("cmd-1", 3L, command, 1_000L, state)
        val digest = LearningStateCodec.digest(change)
        assertTrue(Regex("[0-9a-f]{64}").matches(digest))
        assertEquals(digest, LearningStateCodec.digest(change.copy(nextState = state.copy(records = records.reversed().associateBy { it.cardId }))))
        listOf(
            change.copy(commandId = "cmd-2"),
            change.copy(expectedRevision = 4L),
            change.copy(processedAtMs = 1_001L),
            change.copy(command = command.copy(status = KNOWN)),
            change.copy(command = command.copy(cardId = g02)),
            change.copy(nextState = state.copy(pendingAnswer = null)),
            change.copy(nextState = state.copy(history = history.take(1))),
            change.copy(nextState = state.copy(records = state.records + (g01 to records[1].copy(everMissed = false)))),
            change.copy(command = LearningCommand.Undo(UndoToken(LearningState.EMPTY, SessionId("s1"), g01, "cmd-0"))),
            change.copy(command = LearningCommand.Undo(UndoToken(state, SessionId("s1"), g01, "cmd-0"))),
            change.copy(command = LearningCommand.StartSession(SessionRequest.Review(ReviewScope.All), listOf(g01))),
            change.copy(command = LearningCommand.StartSession(SessionRequest.Review(ReviewScope.All), listOf(g01), replaceActive = true)),
            change.copy(command = LearningCommand.ResetLearning),
            change.copy(command = LearningCommand.SkipImage(SessionId("s1"), g01)),
            change.copy(command = LearningCommand.AcknowledgeAnswer(SessionId("s1"), g01)),
        ).map(LearningStateCodec::digest).plus(digest).also { all ->
            assertEquals("every input must change the digest", all.size, all.toSet().size)
        }
    }

    @Test fun studyDaysRoundTripAndOldRowsReadAsNone() { // STK-08
        val studied = state.copy(studyDays = mapOf(LocalDateKey("2026-10-24") to 12, LocalDateKey("2026-10-25") to 3))
        assertEquals(studied, decoded(LearningStateCodec.encode(studied)))
        val withoutField = JSONObject(LearningStateCodec.encode(state)).apply { remove("studyDays") }.toString()
        assertEquals("a row saved before study days existed has none", state, decoded(withoutField))
        val digest = LearningStateCodec.digest(LearningChange("c", 0L, LearningCommand.ResetLearning, 1L, state))
        assertTrue("study days are part of the digest",
            digest != LearningStateCodec.digest(LearningChange("c", 0L, LearningCommand.ResetLearning, 1L, studied)))
        listOf<JSONObject.() -> Unit>(
            { put("studyDays", JSONObject().put("2026-13-40", 2)) },
            { put("studyDays", JSONObject().put("yesterday", 2)) },
            { put("studyDays", JSONObject().put("2026-10-25", 0)) },
            { put("studyDays", JSONObject().put("2026-10-25", "two")) },
            { put("studyDays", "none") },
        ).forEach { damage ->
            val broken = JSONObject(LearningStateCodec.encode(studied)).apply(damage).toString()
            assertEquals(broken, DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode(broken, LearningStateCodec.PAYLOAD_SCHEMA_VERSION, history))
        }
    }

    @Test fun catalogRepairDigestUsesTheFrozenIdsIndependentOfSetOrder() {
        val change = LearningChange("repair", 3L, LearningCommand.ReconcileCatalog(linkedSetOf(g01, g02)), 1_000L, state)
        assertEquals(LearningStateCodec.digest(change), LearningStateCodec.digest(change.copy(
            command = LearningCommand.ReconcileCatalog(linkedSetOf(g02, g01)))))
        assertNotEquals(LearningStateCodec.digest(change), LearningStateCodec.digest(change.copy(
            command = LearningCommand.ReconcileCatalog(setOf(g01)))))
    }

    @Test fun damagedPayloadIsAReadErrorNeverAnEmptyState() { // DB-12 at the codec level
        val version = LearningStateCodec.PAYLOAD_SCHEMA_VERSION
        val valid = LearningStateCodec.encode(state)
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode("{\"records\":", version))
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode("{}", version))
        assertEquals(DecodeResult.Failed(StoreFailure.UNSUPPORTED_SCHEMA), LearningStateCodec.decode(valid, version + 1, history))
        listOf<JSONObject.() -> Unit>(
            { getJSONObject("records").getJSONObject("g01").put("level", 6) },
            { getJSONObject("records").getJSONObject("g01").put("level", "one") },
            { getJSONObject("records").getJSONObject("g01").put("wrongCount", -1) },
            { getJSONObject("records").getJSONObject("g01").remove("everMissed") },
            { put("pendingAnswer", "g02") },
        ).forEach { damage ->
            val broken = JSONObject(valid).apply(damage).toString()
            assertEquals(broken, DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode(broken, version, history))
        }
        val badRow = history + history[0].copy(toLevel = 0)
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode(valid, version, badRow))
    }
}
