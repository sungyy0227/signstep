package com.koreansignswipe.data.storage

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.StudyHistoryEntry
import com.koreansignswipe.domain.model.StudyMethod
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** MEM-09/10: payload version 1 (latest choice only) becomes memory levels once, without invented history. */
class LearningStateMigrationTest {
    private val g01 = CardId("g01")
    private val g02 = CardId("g02")
    private val g03 = CardId("g03")

    /** Exactly what the Phase 3–6 codec wrote: a REVIEW answer still pending in an active session. */
    private val v1Payload = """{"pendingAnswer":"g01","records":{""" +
        """"g01":{"lastClassifiedAtMs":1000,"nextReviewAtMs":86401000,"status":"REVIEW"},""" +
        """"g02":{"lastClassifiedAtMs":5,"nextReviewAtMs":604800005,"status":"KNOWN"}},""" +
        """"session":{"cardIds":["g01","g03"],"cursor":1,"exclusions":[],"id":"s1","initialCount":2,"lifecycle":"ACTIVE",""" +
        """"origin":{"category":"food","mode":"NEW"},"results":{"g01":"REVIEW"},"startedAtMs":900}}"""

    private fun decode(payload: String, version: Int, rows: List<StudyHistoryEntry> = emptyList()) =
        LearningStateCodec.decode(payload, version, rows)

    private fun decoded(payload: String, version: Int) =
        (decode(payload, version) as? DecodeResult.Decoded)?.state ?: error("must decode: ${decode(payload, version)}")

    @Test fun legacyReviewBecomesLevelOneWithMistake() { // MEM-09, AC-30
        val state = decoded(v1Payload, 1)
        assertEquals(LearningRecord(g01, 1, 86_401_000L, 1_000L, 0, 0, true), state.records[g01])
        assertEquals(LearningRecord(g02, 3, 604_800_005L, 5L, 0, 0, false), state.records[g02])
        assertEquals("no invented history", emptyList<StudyHistoryEntry>(), state.history)
        assertEquals(mapOf(g01 to REVIEW), state.session?.results)
        assertEquals(listOf(g01, g03), state.session?.cardIds)
        assertEquals(g01, state.pendingAnswer)
        assertEquals(REVIEW, state.records.getValue(g01).status)
        assertEquals(KNOWN, state.records.getValue(g02).status)
    }

    @Test fun migrationRunsOnce() { // MEM-10
        val migrated = decoded(v1Payload, 1)
        val rewritten = LearningStateCodec.encode(migrated)
        assertEquals(migrated, decoded(rewritten, LearningStateCodec.PAYLOAD_SCHEMA_VERSION))
        assertEquals(rewritten, LearningStateCodec.encode(decoded(rewritten, LearningStateCodec.PAYLOAD_SCHEMA_VERSION)))
        // A version 2 level-1 record without a mistake stays that way: version 2 is never converted again.
        val untouched = JSONObject(rewritten).apply {
            getJSONObject("records").getJSONObject("g01").put("everMissed", false)
        }.toString()
        assertEquals(false, decoded(untouched, 2).records.getValue(g01).everMissed)
    }

    @Test fun legacyPayloadWithHistoryRowsOrUnknownValuesIsDamage() {
        val row = StudyHistoryEntry(g01, StudyMethod.SWIPE, false, 1_000L, 0, 1, null, 86_401_000L)
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), decode(v1Payload, 1, listOf(row)))
        val badStatus = JSONObject(v1Payload).apply { getJSONObject("records").getJSONObject("g01").put("status", "MAYBE") }
        assertEquals(DecodeResult.Failed(StoreFailure.CORRUPTED), decode(badStatus.toString(), 1))
        assertEquals(DecodeResult.Failed(StoreFailure.UNSUPPORTED_SCHEMA), decode(v1Payload, 3))
        assertEquals(DecodeResult.Failed(StoreFailure.UNSUPPORTED_SCHEMA), decode(v1Payload, 0))
    }
}
