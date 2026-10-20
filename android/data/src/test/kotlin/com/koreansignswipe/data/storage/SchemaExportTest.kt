package com.koreansignswipe.data.storage

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Schema v1 is exported and versioned in git; it holds no per-language translation columns. */
class SchemaExportTest {
    private val schemas = File(requireNotNull(System.getProperty("androidProjectRoot")),
        "data/schemas/com.koreansignswipe.data.storage.SignSwipeDatabase")

    @Test fun versionOneSchemaIsExportedWithThreeTables() {
        assertEquals(listOf("1.json"), schemas.list()?.sorted())
        val database = JSONObject(File(schemas, "1.json").readText()).getJSONObject("database")
        assertEquals(1, database.getInt("version"))
        val entities = database.getJSONArray("entities")
        val columns = (0 until entities.length()).associate { index ->
            val entity = entities.getJSONObject(index)
            val fields = entity.getJSONArray("fields")
            entity.getString("tableName") to (0 until fields.length()).map { fields.getJSONObject(it).getString("columnName") }.toSet()
        }
        assertEquals(setOf("learning_state", "app_preferences", "command_receipts"), columns.keys)
        assertEquals(setOf("singletonId", "revision", "schemaVersion", "payloadJson"), columns["learning_state"])
        assertEquals(setOf("singletonId", "onboardingComplete", "selectedVoiceId", "preferencesRevision"), columns["app_preferences"])
        assertEquals(setOf("commandId", "requestDigest", "committedRevision"), columns["command_receipts"])
        val all = columns.values.flatten()
        assertTrue("no locale columns: $all", all.none { it.contains("locale", true) || it.contains("meaning", true) || it.endsWith("Ja") })
    }
}
