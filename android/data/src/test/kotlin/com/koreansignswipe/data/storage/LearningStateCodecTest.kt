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
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.Session
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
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
        LearningRecord(g02, KNOWN, 5L, 604_800_005L),
        LearningRecord(g01, REVIEW, 1_000L, 86_401_000L),
    )
    private fun session(origin: SessionRequest) = Session(
        id = SessionId("s1"), origin = origin, cardIds = listOf(g01, g02), cursor = 1, initialCount = 3,
        exclusions = listOf(Exclusion(g03, ExclusionReason.IMAGE_UNAVAILABLE)), results = mapOf(g01 to REVIEW),
        lifecycle = SessionLifecycle.ACTIVE, startedAtMs = 900L,
    )
    private val state = LearningState(records.associateBy { it.cardId }, session(SessionRequest.NewInCategory(CategoryId("food"))), g01)

    private fun decoded(payload: String) =
        (LearningStateCodec.decode(payload, LearningStateCodec.PAYLOAD_SCHEMA_VERSION) as? DecodeResult.Decoded)?.state
            ?: error("must decode: ${LearningStateCodec.decode(payload, LearningStateCodec.PAYLOAD_SCHEMA_VERSION)}")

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
        assertEquals(LearningState.EMPTY, decoded(LearningStateCodec.encode(LearningState.EMPTY)))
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

    @Test fun damagedPayloadIsAReadErrorNeverAnEmptyState() { // DB-12 at the codec level
        val version = LearningStateCodec.PAYLOAD_SCHEMA_VERSION
        val valid = LearningStateCodec.encode(state)
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode("{\"records\":", version))
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode("{}", version))
        assertEquals(DecodeResult.Failed(StoreFailure.UNSUPPORTED_SCHEMA), LearningStateCodec.decode(valid, version + 1))
        val wrongStatus = JSONObject(valid).apply { getJSONObject("records").getJSONObject("g01").put("status", "MAYBE") }
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode(wrongStatus.toString(), version))
        val contradictory = JSONObject(valid).apply { put("pendingAnswer", "g02") }
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), LearningStateCodec.decode(contradictory.toString(), version))
    }
}
