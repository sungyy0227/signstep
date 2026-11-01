package com.koreansignswipe.data.storage

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Schema v1 is exported and versioned in git; it holds no per-language translation columns.
 * study_history joined v1 before the first release (P6B), so no migration path exists or is needed.
 */
class SchemaExportTest {
    private val schemas = File(requireNotNull(System.getProperty("androidProjectRoot")),
        "data/schemas/com.koreansignswipe.data.storage.SignSwipeDatabase")

    @Test fun versionOneSchemaIsExportedWithFourTables() {
        assertEquals(listOf("1.json", "2.json", "3.json", "4.json"), schemas.list()?.sorted())
        val database = JSONObject(File(schemas, "1.json").readText()).getJSONObject("database")
        assertEquals(1, database.getInt("version"))
        val entities = database.getJSONArray("entities")
        val columns = (0 until entities.length()).associate { index ->
            val entity = entities.getJSONObject(index)
            val fields = entity.getJSONArray("fields")
            entity.getString("tableName") to (0 until fields.length()).map { fields.getJSONObject(it).getString("columnName") }.toSet()
        }
        assertEquals(setOf("learning_state", "app_preferences", "command_receipts", "study_history"), columns.keys)
        assertEquals(setOf("singletonId", "revision", "schemaVersion", "payloadJson"), columns["learning_state"])
        assertEquals(setOf("singletonId", "onboardingComplete", "selectedVoiceId", "preferencesRevision", "quizGrading"), columns["app_preferences"])
        assertEquals(setOf("commandId", "requestDigest", "committedRevision"), columns["command_receipts"])
        assertEquals(setOf("position", "cardId", "method", "correct", "atMs", "fromLevel", "toLevel", "previousNextReviewAtMs",
            "nextReviewAtMs"), columns["study_history"])
        val all = columns.values.flatten()
        assertTrue("no locale columns: $all", all.none { it.contains("locale", true) || it.contains("meaning", true) || it.endsWith("Ja") })
    }

    /** v3 adds saved shops (FR-42): IDs and a time only; the words and the app language are never stored. */
    @Test fun versionThreeAddsSavedShopsWithoutLanguageColumns() {
        val database = JSONObject(File(schemas, "3.json").readText()).getJSONObject("database")
        assertEquals(3, database.getInt("version"))
        val entities = database.getJSONArray("entities")
        val shops = (0 until entities.length()).map { entities.getJSONObject(it) }.single { it.getString("tableName") == "shop_interpretations" }
        val fields = shops.getJSONArray("fields").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("columnName") }.toSet() }
        assertEquals(setOf("requestId", "status", "categoryId", "descriptionId", "level", "taxonomyVersion", "modelVersion", "savedAt"), fields)
    }
}
