package com.koreansignswipe.data.storage

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.Exclusion
import com.koreansignswipe.domain.model.ExclusionReason
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.Session
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.StudyHistoryEntry
import com.koreansignswipe.domain.model.StudyMethod
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

sealed interface DecodeResult {
    data class Decoded(val state: LearningState) : DecodeResult
    data class Failed(val reason: StoreFailure) : DecodeResult
}

/**
 * Learning payload <-> canonical JSON, kept out of the core. Encoding sorts every object key, so the
 * same state always yields the same text, and [digest] (SHA-256 of a canonical change) is stable.
 * History is not part of the payload: it lives in study_history rows and is passed to [decode].
 */
object LearningStateCodec {
    /** 2 = memory levels (P6B). 1 = latest swipe choice only, read through [LearningStateMigration]. */
    const val PAYLOAD_SCHEMA_VERSION = 2

    fun encode(state: LearningState): String = canonical(stateTree(state, withHistory = false))

    /** Unknown versions, unparsable text and contradictory states are read errors, never an empty state. */
    fun decode(payloadJson: String, schemaVersion: Int, history: List<StudyHistoryEntry> = emptyList()): DecodeResult {
        val state = try {
            when (schemaVersion) {
                PAYLOAD_SCHEMA_VERSION -> parseState(JSONObject(payloadJson))
                // Version 1 had no history table rows, so rows next to it are a contradiction.
                LearningStateMigration.LEGACY_PAYLOAD_VERSION ->
                    if (history.isEmpty()) parseState(LearningStateMigration.recordsFromV1(JSONObject(payloadJson)))
                    else return DecodeResult.Failed(StoreFailure.CORRUPTED)
                else -> return DecodeResult.Failed(StoreFailure.UNSUPPORTED_SCHEMA)
            }.copy(history = history)
        } catch (_: JSONException) {
            return DecodeResult.Failed(StoreFailure.CORRUPTED)
        } catch (_: IllegalArgumentException) {
            return DecodeResult.Failed(StoreFailure.CORRUPTED)
        }
        return if (state.invariantViolations().isEmpty()) DecodeResult.Decoded(state) else DecodeResult.Failed(StoreFailure.CORRUPTED)
    }

    fun historyRows(history: List<StudyHistoryEntry>, from: Int = 0): List<StudyHistoryEntity> =
        history.drop(from).mapIndexed { index, e ->
            StudyHistoryEntity(from + index, e.cardId.value, e.method.name, e.correct, e.atMs, e.fromLevel, e.toLevel,
                e.previousNextReviewAtMs, e.nextReviewAtMs)
        }

    /** Rows must be numbered 0, 1, 2… with known methods; anything else is damage. */
    fun historyOf(rows: List<StudyHistoryEntity>): List<StudyHistoryEntry>? = rows.mapIndexed { index, row ->
        val method = StudyMethod.entries.firstOrNull { it.name == row.method }
        if (row.position != index || method == null) return null
        StudyHistoryEntry(CardId(row.cardId), method, row.correct, row.atMs, row.fromLevel, row.toLevel,
            row.previousNextReviewAtMs, row.nextReviewAtMs)
    }

    /** Covers command, expected revision, session/card, frozen time and the whole next payload. */
    fun digest(change: LearningChange): String {
        val text = canonical(mapOf(
            "commandId" to change.commandId,
            "expectedRevision" to change.expectedRevision,
            "processedAtMs" to change.processedAtMs,
            "command" to commandTree(change.command),
            "nextState" to stateTree(change.nextState, withHistory = true),
        ))
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun stateTree(state: LearningState, withHistory: Boolean): Map<String, Any?> = mapOf(
        "records" to state.records.values.associate { r ->
            r.cardId.value to mapOf("level" to r.level, "nextReviewAtMs" to r.nextReviewAtMs, "lastStudiedAtMs" to r.lastStudiedAtMs,
                "correctCount" to r.correctCount, "wrongCount" to r.wrongCount, "everMissed" to r.everMissed)
        },
        "session" to state.session?.let { s ->
            mapOf(
                "id" to s.id.value,
                "origin" to requestTree(s.origin),
                "cardIds" to s.cardIds.map { it.value },
                "cursor" to s.cursor,
                "initialCount" to s.initialCount,
                "exclusions" to s.exclusions.map { mapOf("cardId" to it.cardId.value, "reason" to it.reason.name) },
                "results" to s.results.entries.associate { (id, status) -> id.value to status.name },
                "lifecycle" to s.lifecycle.name,
                "startedAtMs" to s.startedAtMs,
            )
        },
        "pendingAnswer" to state.pendingAnswer?.value,
    ) + studyDaysTree(state) + if (withHistory) mapOf("history" to state.history.map { e ->
        mapOf("cardId" to e.cardId.value, "method" to e.method.name, "correct" to e.correct, "atMs" to e.atMs,
            "fromLevel" to e.fromLevel, "toLevel" to e.toLevel, "previousNextReviewAtMs" to e.previousNextReviewAtMs,
            "nextReviewAtMs" to e.nextReviewAtMs)
    }) else emptyMap()

    /** Left out while empty, so payloads and digests of states without study days stay as they were. */
    private fun studyDaysTree(state: LearningState): Map<String, Any?> =
        if (state.studyDays.isEmpty()) emptyMap() else mapOf("studyDays" to state.studyDays.entries.associate { (day, count) -> day.value to count })

    private fun requestTree(request: SessionRequest): Map<String, Any?> = when (request) {
        is SessionRequest.NewInCategory -> mapOf("mode" to "NEW", "category" to request.categoryId.value)
        is SessionRequest.Browse -> mapOf("mode" to "BROWSE", "category" to request.categoryId.value, "setIndex" to request.setIndex)
        is SessionRequest.Review -> when (val scope = request.scope) {
            ReviewScope.All -> mapOf("mode" to "REVIEW", "scope" to "ALL")
            is ReviewScope.Session -> mapOf("mode" to "REVIEW", "scope" to "SESSION",
                "sessionId" to scope.sessionId.value, "cardIds" to scope.cardIds.map { it.value })
        }
    }

    private fun commandTree(command: LearningCommand): Map<String, Any?> = when (command) {
        is LearningCommand.StartSession -> mapOf("type" to "START_SESSION", "request" to requestTree(command.request),
            "cardIds" to command.cardIds.map { it.value }, "replaceActive" to command.replaceActive)
        is LearningCommand.Classify -> mapOf("type" to "CLASSIFY", "sessionId" to command.sessionId.value,
            "cardId" to command.cardId.value, "status" to command.status.name)
        is LearningCommand.AcknowledgeAnswer -> mapOf("type" to "ACKNOWLEDGE_ANSWER", "sessionId" to command.sessionId.value,
            "cardId" to command.cardId.value)
        is LearningCommand.Undo -> mapOf("type" to "UNDO", "sessionId" to command.token.sessionId.value,
            "classifiedCardId" to command.token.classifiedCardId.value,
            "classificationCommandId" to command.token.classificationCommandId, "previous" to stateTree(command.token.previous, withHistory = true))
        is LearningCommand.CorrectKnownToReview -> mapOf("type" to "CORRECT_KNOWN_TO_REVIEW", "cardId" to command.cardId.value,
            "sessionId" to command.token.sessionId.value, "classificationCommandId" to command.token.classificationCommandId,
            "previous" to stateTree(command.token.previous, withHistory = true))
        is LearningCommand.AnswerQuiz -> mapOf("type" to "ANSWER_QUIZ", "cardId" to command.cardId.value,
            "chosenId" to command.chosenId.value, "itemId" to command.itemId)
        is LearningCommand.SkipImage -> mapOf("type" to "SKIP_IMAGE", "sessionId" to command.sessionId.value, "cardId" to command.cardId.value)
        is LearningCommand.ReconcileCatalog -> mapOf("type" to "RECONCILE_CATALOG", "availableCardIds" to command.availableCardIds.map { it.value }.sorted())
        LearningCommand.ResetLearning -> mapOf("type" to "RESET_LEARNING")
    }

    private fun parseState(json: JSONObject): LearningState {
        val records = json.getJSONObject("records").let { all ->
            all.keys().asSequence().associate { raw ->
                val r = all.getJSONObject(raw)
                CardId(raw) to LearningRecord(CardId(raw), r.getInt("level"), r.getLong("nextReviewAtMs"), r.getLong("lastStudiedAtMs"),
                    r.getInt("correctCount"), r.getInt("wrongCount"), r.getBoolean("everMissed"))
            }
        }
        val session = if (json.isNull("session")) null else json.getJSONObject("session").let { s ->
            Session(
                id = SessionId(s.getString("id")),
                origin = parseRequest(s.getJSONObject("origin")),
                cardIds = s.getJSONArray("cardIds").strings().map(::CardId),
                cursor = s.getInt("cursor"),
                initialCount = s.getInt("initialCount"),
                exclusions = s.getJSONArray("exclusions").let { list ->
                    List(list.length()) { i ->
                        list.getJSONObject(i).let { Exclusion(CardId(it.getString("cardId")), ExclusionReason.valueOf(it.getString("reason"))) }
                    }
                },
                results = s.getJSONObject("results").let { r ->
                    r.keys().asSequence().associate { CardId(it) to LearningStatus.valueOf(r.getString(it)) }
                },
                lifecycle = SessionLifecycle.valueOf(s.getString("lifecycle")),
                startedAtMs = s.getLong("startedAtMs"),
            )
        }
        val pending = if (json.isNull("pendingAnswer")) null else CardId(json.getString("pendingAnswer"))
        return LearningState(records, session, pending, studyDays = parseStudyDays(json))
    }

    /** A row saved before study days existed has none (STK-08); a malformed day or count is damage. */
    private fun parseStudyDays(json: JSONObject): Map<LocalDateKey, Int> {
        if (!json.has("studyDays")) return emptyMap()
        val days = json.get("studyDays") as? JSONObject ?: throw JSONException("studyDays is not an object")
        return days.keys().asSequence().associate { raw ->
            require(LocalDateKey.isValid(raw)) { "bad study day $raw" }
            LocalDateKey(raw) to days.getInt(raw)
        }
    }

    private fun parseRequest(json: JSONObject): SessionRequest = when (json.getString("mode")) {
        "NEW" -> SessionRequest.NewInCategory(CategoryId(json.getString("category")))
        "BROWSE" -> SessionRequest.Browse(CategoryId(json.getString("category")), json.getInt("setIndex"))
        "REVIEW" -> when (json.getString("scope")) {
            "ALL" -> SessionRequest.Review(ReviewScope.All)
            "SESSION" -> SessionRequest.Review(ReviewScope.Session(SessionId(json.getString("sessionId")),
                json.getJSONArray("cardIds").strings().map(::CardId)))
            else -> throw JSONException("unknown review scope")
        }
        else -> throw JSONException("unknown session mode")
    }

    private fun JSONArray.strings(): List<String> = List(length()) { getString(it) }

    private fun canonical(value: Any?): String = StringBuilder().also { it.write(value) }.toString()

    private fun StringBuilder.write(value: Any?) {
        when (value) {
            null -> append("null")
            is String -> quote(value)
            is Boolean, is Int, is Long -> append(value.toString())
            is Map<*, *> -> {
                append('{')
                value.entries.sortedBy { it.key as String }.forEachIndexed { index, (key, item) ->
                    if (index > 0) append(',')
                    quote(key as String)
                    append(':')
                    write(item)
                }
                append('}')
            }
            is List<*> -> {
                append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) append(',')
                    write(item)
                }
                append(']')
            }
            else -> error("not encodable: ${value::class}")
        }
    }

    private fun StringBuilder.quote(text: String) {
        append('"')
        text.forEach { c ->
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c < ' ' -> append("\\u%04x".format(c.code))
                else -> append(c)
            }
        }
        append('"')
    }
}
