package com.koreansignswipe.data.catalog

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Invoked with editorialRelease=true by verifyEditorialRelease and release builds. */
class EditorialReleaseTest {
    private val root = File(requireNotNull(System.getProperty("androidProjectRoot")))
    @Test fun releaseGate() = verify(root, System.getProperty("editorialRelease") == "true")
    private fun verify(root: File, release: Boolean) {
        val assets = File(root, "data/src/main/assets")
        val errors = mutableListOf<String>()
        val cards = JSONObject(File(assets, "catalog/cards.json").readText()).getJSONArray("cards")
        for (tag in listOf("en", "ja", "zh-CN", "zh-TW")) {
            val pack = JSONObject(File(assets, "explanations/$tag.json").readText()).getJSONObject("cards")
            if (pack.length() != cards.length()) errors += "$tag: expected ${cards.length()} explanations"
            for (i in 0 until cards.length()) {
                val card = cards.getJSONObject(i)
                val id = card.getString("id")
                val item = pack.optJSONObject(id)
                if (item == null) errors += "$tag/$id: missing" else
                    errors += EditorialValidator.errors(item, card.getInt("meaningRevision")).map { "$tag/$id: $it" }
            }
        }
        // File-level reviews also cover labels, quiz prompts and every UI key, bound to exact bytes.
        val csv = File(root, "docs/localization-review.csv").readLines().drop(1).filter { it.isNotBlank() }.map { it.split(',') }
        val expected = listOf("data/src/main/assets/explanations/en.json", "data/src/main/assets/explanations/ja.json",
            "data/src/main/assets/quiz/questions.json", "data/src/main/assets/quiz/questions-ja.json",
            "app/src/main/res/values/strings.xml", "app/src/main/res/values-ja/strings.xml",
            "data/src/main/assets/missions/en.json", "data/src/main/assets/missions/ja.json",
            "data/src/main/assets/interpret/en.json", "data/src/main/assets/interpret/ja.json") + listOf("zh-CN", "zh-TW").flatMap { tag -> listOf(
            "data/src/main/assets/explanations/$tag.json", "data/src/main/assets/quiz/$tag.json",
            "data/src/main/assets/missions/$tag.json", "data/src/main/assets/interpret/$tag.json",
            "app/src/main/res/values-b+zh+${if (tag == "zh-CN") "Hans" else "Hant"}/strings.xml") }
        assertEquals("review inventory must cover all language assets", expected.toSet(), csv.map { it[0] }.toSet())
        assertEquals(expected.size, csv.size)
        csv.forEach { row ->
            assertEquals("CSV columns", 8, row.size)
            val review = JSONObject().put("status", row[2]).put("reviewerId", row[3]).put("meaningReviewerId", row[4])
                .put("reviewedAt", row[5]).put("sourceRevision", row[6]).put("contentSha256", row[7])
            val source = EditorialValidator.sha256(File(assets, "catalog/cards.json").readBytes())
            errors += EditorialValidator.reviewErrors(review, source, EditorialValidator.sha256(File(root, row[0]).readBytes())).map { "${row[0]}: $it" }
        }
        if (release) assertEquals("Independent review required:\n${errors.joinToString("\n")}", emptyList<String>(), errors)
        // Debug QA permits drafts and approvals alike. draftCannotShip tests rejection with a fixture.
    }
    @Test fun approvedFixturePassesDebugAndReleaseChecks() {
        val fixture = kotlin.io.path.createTempDirectory("editorial-approved-").toFile()
        try {
            val csv = File(root, "docs/localization-review.csv").readLines()
            val catalog = File(fixture, "data/src/main/assets/catalog/cards.json")
            catalog.parentFile.mkdirs()
            File(root, "data/src/main/assets/catalog/cards.json").copyTo(catalog)
            val rows = csv.drop(1).filter { it.isNotBlank() }.map { line ->
                val row = line.split(',').toMutableList()
                val file = File(fixture, row[0]); file.parentFile.mkdirs()
                File(root, row[0]).copyTo(file)
                if (row[0].contains("/explanations/")) {
                    val pack = JSONObject(file.readText())
                    val cards = pack.getJSONObject("cards")
                    cards.keys().forEach { id ->
                        val item = cards.getJSONObject(id)
                        item.put("review", JSONObject().put("status", "approved").put("reviewerId", "fixture-editor")
                            .put("meaningReviewerId", "fixture-cross-reviewer").put("reviewedAt", "2026-10-27")
                            .put("sourceRevision", item.getInt("sourceMeaningRevision").toString())
                            .put("contentSha256", EditorialValidator.contentHash(item)))
                    }
                    file.writeText(pack.toString())
                }
                row[2] = "approved"; row[3] = "fixture-editor"; row[4] = "fixture-cross-reviewer"
                row[5] = "2026-10-27"; row[7] = EditorialValidator.sha256(file.readBytes())
                row.joinToString(",")
            }
            File(fixture, "docs").mkdirs()
            File(fixture, "docs/localization-review.csv").writeText((listOf(csv.first()) + rows).joinToString("\n"))
            verify(fixture, false)
            verify(fixture, true)
        } finally { fixture.deleteRecursively() }
    }
}
