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
import com.koreansignswipe.fixtures.FixtureCards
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

    @Test fun loadsTwentyLanguageIndependentCardsTenSevenThree() {
        val catalog = loaded().catalog
        assertEquals(FixtureCards.all, catalog.cards)
        assertEquals(FixtureCards.categories, catalog.categories)
        assertEquals(listOf(10, 7, 3), catalog.categories.map { c -> catalog.cards.count { it.categoryId == c.id } })
        val raw = File(assetsDir, "catalog/cards.json").readText()
        listOf("meaning", "context", "meaningEn", "contextJa").forEach { assertFalse("cards.json is locale independent: $it", "\"$it\"" in raw) }
    }

    /** The prototype content as index.html embeds it is the single source of the 20 cards. */
    @Test fun cardsAndEnglishPackMatchPrototypeContentJs() = runBlocking {
        val content = File(repoRoot, "src/content.js").readText()
        assertTrue("index.html must embed src/content.js verbatim", File(repoRoot, "index.html").readText().contains(content.trim()))
        val quoted = "'((?:[^'\\\\]|\\\\.)*)'"
        val rows = Regex("\\[$quoted,$quoted,$quoted,$quoted,$quoted,$quoted]").findAll(content).map { it.groupValues.drop(1) }.toList()
        assertEquals(20, rows.size)
        val labels = (adapter.readLabels(LearnerLocale("en")) as LabelsResult.Found).labels
        rows.forEach { row ->
            val (id, category, korean, meaning, context) = row
            val location = row[5]
            val card = loaded().catalog.cards.single { it.id == CardId(id) }
            assertEquals(id, CategoryId(category), card.categoryId)
            assertEquals(id, korean, card.koreanText)
            assertEquals(id, location, labels.locations[card.locationId])
            val found = adapter.readExplanation(CardId(id), LearnerLocale("en")) as ExplanationResult.Found
            assertEquals(id, meaning, found.explanation.meaning)
            assertEquals(id, context, found.explanation.context)
            assertEquals(id, EditorialStatus.DRAFT, found.explanation.review.status)
        }
        Regex("\\{id:'(\\w+)',name:$quoted,hint:$quoted").findAll(content).forEach { match ->
            val (id, name, hint) = match.destructured
            assertEquals(name, labels.categories[CategoryId(id)]?.name)
            assertEquals(hint, labels.categories[CategoryId(id)]?.hint)
        }
        val source = JSONObject(File(assetsDir, "catalog/cards.json").readText()).getJSONObject("source")
        assertEquals("cards.json must be re-extracted when content.js changes", sha256(File(repoRoot, "src/content.js")), source.getString("sha256"))
    }

    @Test fun everySceneIsBundledWithTheSourceHash() {
        val scenes = JSONObject(File(assetsDir, "catalog/cards.json").readText()).getJSONObject("scenes")
        assertEquals(20, scenes.length())
        loaded().catalog.cards.forEach { card ->
            val scene = scenes.getJSONObject(card.photoAssetId.value)
            val bundledFile = File(assetsDir, scene.getString("path"))
            val sourceFile = File(repoRoot, "assets/scenes/${card.photoAssetId.value}.jpg")
            assertEquals(card.id.value, sha256(sourceFile), sha256(bundledFile))
            assertEquals(card.id.value, scene.getString("sha256"), sha256(bundledFile))
        }
    }

    @Test fun everySceneSaysItIsAFictionalGeneratedScene() { // SC-07 About this scene, from assets/photo-credits.json
        val credits = JSONObject(File(repoRoot, "assets/photo-credits.json").readText())
        val scenes = loaded().catalog.scenes
        assertEquals(20, scenes.size)
        loaded().catalog.cards.forEach { card ->
            val credit = credits.getJSONObject(card.photoAssetId.value)
            val source = scenes.getValue(card.photoAssetId)
            assertEquals(card.id.value, credit.getBoolean("fictional"), source.fictional)
            assertEquals(card.id.value, credit.getString("modification"), source.modification)
        }
        val cards = JSONObject(File(assetsDir, "catalog/cards.json").readText())
        cards.getJSONObject("scenes").getJSONObject("g05").remove("modification")
        val damaged = BundledCatalogAdapter(AssetSource { path ->
            if (path == "catalog/cards.json") cards.toString().byteInputStream() else bundled.open(path)
        }, Dispatchers.Unconfined)
        assertEquals(CatalogResult.Unavailable(CatalogFailure.MALFORMED), runBlocking { damaged.readCards() })
    }

    @Test fun unsupportedLanguageFallsBackToWholeEnglishItem() = runBlocking {
        val japanese = adapter.readExplanation(CardId("g04"), LearnerLocale("ja-JP")) as ExplanationResult.Found
        assertTrue(japanese.isFallback)
        assertEquals(LearnerLocale("ja-JP"), japanese.requested)
        assertEquals(LearnerLocale("en"), japanese.actual)
        assertEquals("Seaweed rice rolls", japanese.explanation.meaning)
        val british = adapter.readExplanation(CardId("g04"), LearnerLocale("en-GB")) as ExplanationResult.Found
        assertFalse(british.isFallback)
        assertTrue((adapter.readLabels(LearnerLocale("ja")) as LabelsResult.Found).isFallback)
        assertEquals(ExplanationResult.Unavailable(LearnerLocale("en"), CatalogFailure.MISSING),
            adapter.readExplanation(CardId("g99"), LearnerLocale("en")))
    }

    @Test fun audioStaysMissingUntilClipsAreBundled() = runBlocking {
        // Phase 11 bundles the 40 clips; until then nothing may claim to be playable or borrow another voice.
        VoiceId.SUPPORTED.forEach { voice ->
            assertEquals(AudioAvailability.Missing, adapter.availableAudio(voice, CardId("g01")))
        }
        val withClip = BundledCatalogAdapter(AssetSource { path ->
            if (path == "audio/gemini/g01.wav") "RIFF".byteInputStream() else bundled.open(path)
        }, Dispatchers.Unconfined)
        assertTrue(withClip.availableAudio(VoiceId.GEMINI, CardId("g01")) is AudioAvailability.Available)
        assertEquals(AudioAvailability.Missing, withClip.availableAudio(VoiceId.TYPECAST, CardId("g01")))
        assertEquals(AudioAvailability.Missing, withClip.availableAudio(VoiceId("other"), CardId("g01")))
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
        assertEquals(ExplanationResult.Unavailable(LearnerLocale("ja"), CatalogFailure.INVALID),
            damaged.readExplanation(CardId("g03"), LearnerLocale("ja")))
        assertTrue(damaged.readExplanation(CardId("g04"), LearnerLocale("en")) is ExplanationResult.Found)
    }

    private fun sha256(file: File): String = file.inputStream().use(::sha256)
    private fun sha256(input: InputStream): String =
        MessageDigest.getInstance("SHA-256").digest(input.readBytes()).joinToString("") { "%02x".format(it) }
}
