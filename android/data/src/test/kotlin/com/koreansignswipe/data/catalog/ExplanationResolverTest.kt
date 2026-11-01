package com.koreansignswipe.data.catalog

import com.koreansignswipe.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ExplanationResolverTest {
    private val root = File(requireNotNull(System.getProperty("androidProjectRoot")))
    private val assets = File(root, "data/src/main/assets")
    private fun json(path: String) = JSONObject(File(assets, path).readText())
    private fun adapter(overrides: Map<String, String?> = emptyMap()) = BundledCatalogAdapter(AssetSource { path ->
        if (path in overrides) overrides[path]?.byteInputStream() else File(assets, path).takeIf { it.isFile }?.inputStream()
    }, Dispatchers.Unconfined)

    @Test fun japanesePackAndQuizAreBundled() = runBlocking {
        val catalog = adapter()
        val cards = (catalog.readCards() as CatalogResult.Loaded).catalog.cards
        cards.forEach { card ->
            val result = catalog.readExplanation(card.id, LearnerLocale("ja-JP")) as ExplanationResult.Found
            assertFalse(card.id.value, result.isFallback)
            assertEquals("ja", result.actual.language)
        }
        val labels = catalog.readLabels(LearnerLocale("ja")) as LabelsResult.Found
        assertFalse(labels.isFallback)
        val quiz = BundledQuizBankAdapter(AssetSource { File(assets, it).takeIf { it.isFile }?.inputStream() }, catalog, Dispatchers.Unconfined)
        val bank = (quiz.readBank(LearnerLocale("ja")) as QuizBankResult.Loaded).bank
        assertEquals(60, bank.items.size)
        assertTrue(bank.items.all { Regex("[ぁ-んァ-ヶ一-龯]").containsMatchIn(it.prompt) })
    }

    @Test fun missingJapaneseContextFallsBackWholeItem() = runBlocking {
        // Synthetic Japanese pack: independent of the draft asset being authored.
        val ja = json("explanations/en.json").put("languageTag", "ja")
        ja.getJSONObject("cards").getJSONObject("g04").put("meaning", "キンパ").remove("context")
        val registry = json("catalog/languages.json")
        registry.getJSONArray("languages").put(JSONObject().put("tag", "ja").put("pack", "explanations/test-ja.json"))
        val result = adapter(mapOf("catalog/languages.json" to registry.toString(), "explanations/test-ja.json" to ja.toString()))
            .readExplanation(CardId("g04"), LearnerLocale("ja")) as ExplanationResult.Found
        assertTrue(result.isFallback)
        assertEquals("Seaweed rice rolls", result.explanation.meaning)
        assertEquals(json("explanations/en.json").getJSONObject("cards").getJSONObject("g04").getString("context"), result.explanation.context)
    }

    @Test fun staleJapaneseRevisionFallsBackAndBrokenQuizFallsBackAsAWhole() = runBlocking {
        val ja = json("explanations/ja.json")
        ja.getJSONObject("cards").getJSONObject("g04").put("sourceMeaningRevision", 999)
        val result = adapter(mapOf("explanations/ja.json" to ja.toString())).readExplanation(CardId("g04"), LearnerLocale("ja")) as ExplanationResult.Found
        assertEquals("en", result.actual.language)
        val source = AssetSource { path -> if (path == "quiz/questions-ja.json") "{".byteInputStream() else File(assets, path).takeIf { it.isFile }?.inputStream() }
        val quiz = BundledQuizBankAdapter(source, adapter(), Dispatchers.Unconfined)
        val fallback = (quiz.readBank(LearnerLocale("ja")) as QuizBankResult.Loaded).bank
        val english = (quiz.readBank(LearnerLocale("en")) as QuizBankResult.Loaded).bank
        assertEquals(english, fallback)
    }

    @Test fun bothDamagedPacksReturnUnavailable() = runBlocking {
        val result = adapter(mapOf("explanations/en.json" to "{", "explanations/ja.json" to "{"))
            .readExplanation(CardId("g04"), LearnerLocale("ja"))
        assertTrue(result is ExplanationResult.Unavailable)
    }

    @Test fun newLanguageDoesNotChangeLearningSchema() = runBlocking {
        val schemas = File(root, "data/schemas").walkTopDown().filter { it.isFile }.associate { it.path to it.readText() }
        val registry = json("catalog/languages.json")
        registry.getJSONArray("languages").put(JSONObject().put("tag", "fr").put("pack", "explanations/fr.json"))
        val pack = json("explanations/en.json").put("languageTag", "fr")
        pack.getJSONObject("cards").getJSONObject("g04").put("meaning", "Rouleaux de riz")
        val catalog = adapter(mapOf("catalog/languages.json" to registry.toString(), "explanations/fr.json" to pack.toString()))
        val found = catalog.readExplanation(CardId("g04"), LearnerLocale("fr")) as ExplanationResult.Found
        assertFalse(found.isFallback)
        assertEquals("Rouleaux de riz", found.explanation.meaning)
        assertEquals((adapter().readCards() as CatalogResult.Loaded).catalog, (catalog.readCards() as CatalogResult.Loaded).catalog)
        assertEquals(schemas, File(root, "data/schemas").walkTopDown().filter { it.isFile }.associate { it.path to it.readText() })
    }
}
