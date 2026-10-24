package com.koreansignswipe.data.storage

import org.json.JSONException
import org.json.JSONObject

/**
 * Payload version 1 (Phases 3–6) kept only the latest swipe choice of each card. It is read as memory
 * levels (SRS 7, AC-30): REVIEW means the learner missed the card at least once, so it becomes level 1
 * with the mistake flag; KNOWN becomes level 3. Dates are kept. Past counts and history cannot be
 * recovered, so counts start at zero and no history is invented. Version 2 is never converted again.
 */
internal object LearningStateMigration {
    const val LEGACY_PAYLOAD_VERSION = 1

    fun recordsFromV1(payload: JSONObject): JSONObject {
        val legacy = payload.getJSONObject("records")
        val records = JSONObject()
        legacy.keys().forEach { id ->
            val old = legacy.getJSONObject(id)
            val missed = when (old.getString("status")) {
                "REVIEW" -> true
                "KNOWN" -> false
                else -> throw JSONException("unknown legacy status")
            }
            records.put(id, JSONObject()
                .put("level", if (missed) 1 else 3)
                .put("nextReviewAtMs", old.getLong("nextReviewAtMs"))
                .put("lastStudiedAtMs", old.getLong("lastClassifiedAtMs"))
                .put("correctCount", 0)
                .put("wrongCount", 0)
                .put("everMissed", missed))
        }
        return JSONObject(payload.toString()).put("records", records)
    }
}
