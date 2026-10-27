package com.koreansignswipe.data.catalog

import java.security.MessageDigest
import java.time.LocalDate
import org.json.JSONObject

/** Release-only checks. Metadata records human review; this validator cannot perform that review. */
object EditorialValidator {
    fun errors(item: JSONObject, sourceRevision: Int): List<String> = buildList {
        if (item.optString("meaning").isBlank() || item.optString("context").isBlank()) add("missing meaning/context")
        if (item.optInt("sourceMeaningRevision", -1) != sourceRevision) add("stale sourceMeaningRevision")
        val review = item.optJSONObject("review")
        addAll(reviewErrors(review, sourceRevision.toString(), contentHash(item)))
    }

    fun reviewErrors(review: JSONObject?, sourceRevision: String, contentHash: String): List<String> = buildList {
        if (review == null) { add("missing review"); return@buildList }
        if (review.optString("status") != "approved") add("not approved")
        val editor = review.optString("reviewerId").takeUnless { it == "null" }.orEmpty()
        val meaningReviewer = review.optString("meaningReviewerId").takeUnless { it == "null" }.orEmpty()
        if (editor.isBlank() || meaningReviewer.isBlank() || editor == meaningReviewer) add("independent reviewers required")
        if (runCatching { LocalDate.parse(review.optString("reviewedAt")) }.isFailure) add("invalid review date")
        if (review.optString("sourceRevision") != sourceRevision) add("stale reviewed source")
        if (review.optString("contentSha256") != contentHash) add("stale reviewed content")
    }

    /** Stable across JSON formatting and key order. The review itself is excluded. */
    fun contentHash(item: JSONObject): String {
        val fields = listOf("meaning", "context", "sourceMeaningRevision")
        return sha256(fields.joinToString("\n") { item.optString(it) }.toByteArray(Charsets.UTF_8))
    }

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
