package com.koreansignswipe.data.catalog

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class EditorialValidatorTest {
    private fun item() = JSONObject("""{"meaning":"キンパ","context":"韓国ののり巻きです。","sourceMeaningRevision":1,"review":{"status":"draft"}}""")
    @Test fun draftCannotShip() { assertTrue(EditorialValidator.errors(item(), 1).isNotEmpty()) }
    @Test fun approvalRequiresIndependentReviewersDateAndCurrentRevision() {
        val item = item()
        item.getJSONObject("review").put("status", "approved")
        assertTrue(EditorialValidator.errors(item, 1).isNotEmpty())
        item.getJSONObject("review").put("reviewerId", "editor").put("meaningReviewerId", "editor")
            .put("reviewedAt", "2026-10-27").put("sourceRevision", 1)
        assertTrue(EditorialValidator.errors(item, 1).isNotEmpty())
        item.getJSONObject("review").put("meaningReviewerId", "cross-reviewer")
        assertTrue(EditorialValidator.errors(item, 2).isNotEmpty())
    }
    @Test fun approvedCurrentFixturePassesButEditingInvalidatesReview() {
        val item = item()
        item.getJSONObject("review").put("status", "approved").put("reviewerId", "fixture-editor")
            .put("meaningReviewerId", "fixture-meaning-reviewer").put("reviewedAt", "2026-10-27")
            .put("sourceRevision", "1").put("contentSha256", EditorialValidator.contentHash(item))
        assertEquals(emptyList<String>(), EditorialValidator.errors(item, 1))
        item.put("context", "changed after review")
        assertTrue(EditorialValidator.errors(item, 1).contains("stale reviewed content"))
    }
}
