package com.koreansignswipe.data.catalog

import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.EditorialStatus
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.VoiceId
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledCatalogAdapterTest {
    private val androidRoot = File(requireNotNull(System.getProperty("androidProjectRoot")))
    private val repoRoot = androidRoot.parentFile
    private val assetsDir = File(androidRoot, "data/src/main/assets")
    private val bundled = AssetSource { path -> File(assetsDir, path).takeIf { it.isFile }?.inputStream() }
    private val adapter = BundledCatalogAdapter(bundled, Dispatchers.Unconfined)

    private fun loaded() = runBlocking { adapter.readCards() } as? CatalogResult.Loaded
        ?: error("catalog must load: ${runBlocking { adapter.readCards() }}")

    @Test fun loadsThirtyLanguageIndependentCardsTenPerCategory() {
        val catalog = loaded().catalog
        val root = JSONObject(File(assetsDir, "catalog/cards.json").readText())
        val vocabulary = org.json.JSONArray(File(repoRoot, root.getJSONObject("source").getString("file")).readText())
        assertEquals(List(vocabulary.length()) { vocabulary.getJSONObject(it).getString("id") }, catalog.cards.map { it.id.value })
        assertEquals(listOf("food", "shops", "places"), catalog.categories.map { it.id.value })
        assertEquals(listOf(10, 10, 10), catalog.categories.map { c -> catalog.cards.count { it.categoryId == c.id } })
        val raw = File(assetsDir, "catalog/cards.json").readText()
        listOf("meaning", "context", "meaningEn", "contextJa").forEach { assertFalse("cards.json is locale independent: $it", "\"$it\"" in raw) }
    }

    /** Android curriculum evolves independently from the preserved HTML prototype. */
    @Test fun cardsMatchTheTrackedAndroidVocabularySource() = runBlocking {
        val root = JSONObject(File(assetsDir, "catalog/cards.json").readText())
        val source = root.getJSONObject("source")
        val sourceFile = File(repoRoot, source.getString("file"))
        assertEquals("tracked vocabulary source hash", sha256(sourceFile), source.getString("sha256"))
        val rows = org.json.JSONArray(sourceFile.readText())
        assertEquals(30, rows.length())
        val catalog = loaded().catalog
        val labels = (adapter.readLabels(LearnerLocale("en")) as LabelsResult.Found).labels
        assertEquals("Travel & facilities", labels.categories[CategoryId("places")]?.name)
        for (index in 0 until rows.length()) {
            val row = rows.getJSONObject(index)
            val card = catalog.cards.single { it.id == CardId(row.getString("id")) }
            assertEquals(card.id.value, row.getString("korean"), card.koreanText)
            assertEquals(card.id.value, CategoryId(row.getString("category")), card.categoryId)
            assertEquals("korean-street", card.locationId.value)
            assertTrue(labels.locations.getValue(card.locationId).contains("fictional"))
            assertTrue(adapter.readExplanation(card.id, LearnerLocale("en")) is ExplanationResult.Found)
        }
    }

    @Test fun everySceneIsBundledWithTheSourceHash() {
        val scenes = JSONObject(File(assetsDir, "catalog/cards.json").readText()).getJSONObject("scenes")
        assertEquals(30, scenes.length())
        loaded().catalog.cards.forEach { card ->
            val scene = scenes.getJSONObject(card.photoAssetId.value)
            val bundledFile = File(assetsDir, scene.getString("path"))
            assertEquals(card.id.value, scene.getString("sha256"), sha256(bundledFile))
        }
    }

    @Test fun everySceneSaysItIsAFictionalGeneratedScene() { // SC-07 About this scene
        val scenes = loaded().catalog.scenes
        assertEquals(30, scenes.size)
        loaded().catalog.cards.forEach { card ->
            val source = scenes.getValue(card.photoAssetId)
            assertTrue(card.id.value, source.fictional)
            assertTrue(card.id.value, source.modification.contains("AI-generated fictional"))
        }
        val cards = JSONObject(File(assetsDir, "catalog/cards.json").readText())
        cards.getJSONObject("scenes").getJSONObject("g05").remove("modification")
        val damaged = BundledCatalogAdapter(AssetSource { path ->
            if (path == "catalog/cards.json") cards.toString().byteInputStream() else bundled.open(path)
        }, Dispatchers.Unconfined)
        assertEquals(CatalogResult.Unavailable(CatalogFailure.MALFORMED), runBlocking { damaged.readCards() })
    }

    @Test fun unsupportedLanguageFallsBackToWholeEnglishItem() = runBlocking {
        val japanese = adapter.readExplanation(CardId("g04"), LearnerLocale("fr-FR")) as ExplanationResult.Found
        assertTrue(japanese.isFallback)
        assertEquals(LearnerLocale("fr-FR"), japanese.requested)
        assertEquals(LearnerLocale("en"), japanese.actual)
        assertEquals("Seaweed rice rolls", japanese.explanation.meaning)
        val british = adapter.readExplanation(CardId("g04"), LearnerLocale("en-GB")) as ExplanationResult.Found
        assertFalse(british.isFallback)
        assertTrue((adapter.readLabels(LearnerLocale("fr")) as LabelsResult.Found).isFallback)
        assertEquals(ExplanationResult.Unavailable(LearnerLocale("en"), CatalogFailure.MISSING),
            adapter.readExplanation(CardId("g99"), LearnerLocale("en")))
    }

    @Test fun damagedCatalogIsUnavailableNeverEmpty() = runBlocking {
        fun overriding(path: String, text: String?) = BundledCatalogAdapter(AssetSource { requested ->
            if (requested == path) text?.byteInputStream() else bundled.open(requested)
        }, Dispatchers.Unconfined)
        val cards = File(assetsDir, "catalog/cards.json").readText()
        assertEquals(CatalogResult.Unavailable(CatalogFailure.MISSING), overriding("catalog/cards.json", null).readCards())
        assertEquals(CatalogResult.Unavailable(CatalogFailure.MALFORMED), overriding("catalog/cards.json", "{").readCards())
        val duplicate = JSONObject(cards).apply { getJSONArray("cards").put(getJSONArray("cards").getJSONObject(0)) }
        assertEquals(CatalogResult.Unavailable(CatalogFailure.INVALID), overriding("catalog/cards.json", duplicate.toString()).readCards())
        val dangling = cards.replaceFirst("\"category\": \"food\"", "\"category\": \"nightlife\"")
        assertEquals(CatalogResult.Unavailable(CatalogFailure.INVALID), overriding("catalog/cards.json", dangling).readCards())
        assertEquals(CatalogResult.Unavailable(CatalogFailure.INVALID), overriding("scenes/g07.jpg", null).readCards())
    }

    @Test fun damagedEnglishItemIsUnavailableNotMixed() = runBlocking {
        val pack = JSONObject(File(assetsDir, "explanations/en.json").readText())
        pack.getJSONObject("cards").getJSONObject("g03").put("context", "")
        val damaged = BundledCatalogAdapter(AssetSource { path ->
            if (path == "explanations/en.json") pack.toString().byteInputStream() else bundled.open(path)
        }, Dispatchers.Unconfined)
        assertEquals(ExplanationResult.Unavailable(LearnerLocale("fr"), CatalogFailure.INVALID),
            damaged.readExplanation(CardId("g03"), LearnerLocale("fr")))
        assertTrue(damaged.readExplanation(CardId("g04"), LearnerLocale("en")) is ExplanationResult.Found)
    }

    private fun sha256(file: File): String = file.inputStream().use(::sha256)
    private fun sha256(input: InputStream): String =
        MessageDigest.getInstance("SHA-256").digest(input.readBytes()).joinToString("") { "%02x".format(it) }
}
