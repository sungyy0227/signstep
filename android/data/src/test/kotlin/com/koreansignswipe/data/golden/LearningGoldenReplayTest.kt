package com.koreansignswipe.data.golden

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StudyMethod
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.domain.model.UndoToken
import com.koreansignswipe.domain.policy.LearningReducer
import com.koreansignswipe.domain.policy.MemoryConfig
import com.koreansignswipe.domain.policy.SelectionPolicy
import com.koreansignswipe.fixtures.FixtureCards
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Replays android/test-fixtures/learning-golden.json (also checked against src/learning.js by
 * android/tools/learning-golden.test.cjs) through the Kotlin core. Lives in data only because
 * domain must not depend on a JSON parser.
 */
class LearningGoldenReplayTest {
    private val golden = JSONObject(File(requireNotNull(System.getProperty("androidProjectRoot")),
        "test-fixtures/learning-golden.json").readText())
    private val cards = FixtureCards.all

    @Test fun memoryConfigMatchesTheGolden() {
        val memory = golden.getJSONObject("memory")
        val config = MemoryConfig.DEFAULT
        assertEquals((0 until memory.getJSONArray("intervalsDays").length()).map { memory.getJSONArray("intervalsDays").getInt(it) },
            config.intervalsDays)
        val start = memory.getJSONObject("startOnCorrect")
        assertEquals(StudyMethod.entries.associateWith { start.getInt(it.name) }, config.startOnCorrect)
        assertEquals(memory.getInt("startOnWrong"), config.startOnWrong)
    }

    @Test fun selectionMatchesHandComputedOrder() {
        val scenarios = golden.getJSONArray("selection").objects()
        assertTrue(scenarios.size >= 10)
        scenarios.forEach { scenario ->
            val actual = SelectionPolicy.select(cards, records(scenario.getJSONObject("records")),
                request(scenario.getJSONObject("request")), scenario.getLong("nowMs"))
            assertEquals(scenario.getString("name"), ids(scenario.getJSONArray("expected")), actual)
        }
    }

    @Test fun transitionsMatchHandComputedStates() {
        golden.getJSONArray("transitions").objects().forEach { scenario ->
            var state = LearningState(records = records(scenario.getJSONObject("initialRecords")))
            var token: UndoToken? = null
            scenario.getJSONArray("steps").objects().forEachIndexed { index, step ->
                val label = "${scenario.getString("name")} #$index ${step.getString("op")}"
                val at = step.getLong("atMs")
                val sessionId = state.session?.id ?: SessionId("none")
                val (command, newSessionId) = when (step.getString("op")) {
                    "start" -> {
                        val request = request(step.getJSONObject("request"))
                        LearningCommand.StartSession(request, SelectionPolicy.select(cards, state.records, request, at)) to
                            SessionId(step.getString("sessionId"))
                    }
                    "classify" -> LearningCommand.Classify(sessionId, CardId(step.getString("card")),
                        LearningStatus.valueOf(step.getString("status"))) to null
                    "acknowledge" -> LearningCommand.AcknowledgeAnswer(sessionId, CardId(step.getString("card"))) to null
                    // The JS runner drops a used snapshot; here the stale token is re-sent and the reducer must refuse it.
                    "undo" -> (token?.let { LearningCommand.Undo(it) } ?: error("$label: no token")) to null
                    "skip" -> LearningCommand.SkipImage(sessionId, CardId(step.getString("card"))) to null
                    "reset" -> LearningCommand.ResetLearning to null
                    else -> error("$label: unknown op")
                }
                when (val result = LearningReducer.reduce(state, command, at, newSessionId)) {
                    is TransitionResult.Rejected -> assertTrue("$label unexpectedly rejected: ${result.reason}", step.optBoolean("rejected"))
                    is TransitionResult.Applied -> {
                        assertTrue("$label must be rejected", !step.optBoolean("rejected"))
                        state = result.next
                        (result.undo as? UndoEffect.Issue)?.let { token = it.token("golden-$index") }
                    }
                }
                step.optJSONObject("expect")?.let { assertEquals(label, canonical(it), canonical(project(state))) }
            }
        }
    }

    private fun request(json: JSONObject): SessionRequest = when (json.getString("mode")) {
        "NEW" -> SessionRequest.NewInCategory(CategoryId(json.getString("category")))
        "BROWSE" -> SessionRequest.Browse(CategoryId(json.getString("category")), json.getInt("set"))
        "REVIEW" -> SessionRequest.Review(json.optJSONArray("sessionCardIds")
            ?.let { ReviewScope.Session(SessionId("golden"), ids(it)) } ?: ReviewScope.All)
        else -> error("mode ${json.getString("mode")}")
    }

    private fun records(json: JSONObject): Map<CardId, LearningRecord> = json.keys().asSequence().associate { raw ->
        val r = json.getJSONObject(raw)
        CardId(raw) to LearningRecord(CardId(raw), r.getInt("level"), r.getLong("nextReviewAtMs"), r.getLong("lastStudiedAtMs"),
            r.getInt("correctCount"), r.getInt("wrongCount"), r.getBoolean("everMissed"))
    }

    /** Same projection as the JS runner. */
    private fun project(state: LearningState): JSONObject = JSONObject().apply {
        put("records", JSONObject().apply {
            state.records.values.forEach { r ->
                put(r.cardId.value, JSONObject().put("level", r.level).put("nextReviewAtMs", r.nextReviewAtMs)
                    .put("lastStudiedAtMs", r.lastStudiedAtMs).put("correctCount", r.correctCount)
                    .put("wrongCount", r.wrongCount).put("everMissed", r.everMissed))
            }
        })
        put("session", state.session?.let { s ->
            JSONObject().put("cardIds", JSONArray(s.cardIds.map { it.value })).put("cursor", s.cursor)
                .put("results", JSONObject().apply { s.results.forEach { (id, status) -> put(id.value, status.name) } })
                .put("lifecycle", s.lifecycle.name).put("initialCount", s.initialCount)
                .put("excluded", JSONArray(s.exclusions.map { it.cardId.value }))
        } ?: JSONObject.NULL)
        put("pendingAnswer", state.pendingAnswer?.value ?: JSONObject.NULL)
        put("history", JSONArray(state.history.map { e ->
            JSONObject().put("cardId", e.cardId.value).put("method", e.method.name).put("correct", e.correct).put("atMs", e.atMs)
                .put("fromLevel", e.fromLevel).put("toLevel", e.toLevel)
                .put("previousNextReviewAtMs", e.previousNextReviewAtMs ?: JSONObject.NULL).put("nextReviewAtMs", e.nextReviewAtMs)
        }))
    }

    /** Order-independent objects, ordered arrays, integral numbers as Long. */
    private fun canonical(value: Any?): Any? = when (value) {
        is JSONObject -> value.keys().asSequence().associateWith { canonical(value.get(it)) }.toSortedMap()
        is JSONArray -> (0 until value.length()).map { canonical(value.get(it)) }
        is Int -> value.toLong()
        is Boolean -> value
        JSONObject.NULL -> null
        else -> value
    }

    private fun ids(json: JSONArray) = (0 until json.length()).map { CardId(json.getString(it)) }
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
