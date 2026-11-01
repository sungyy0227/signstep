package com.koreansignswipe.data.catalog

import com.koreansignswipe.data.interpret.ShopTaxonomyAdapter
import com.koreansignswipe.data.mission.MissionCatalogAdapter
import com.koreansignswipe.domain.model.*
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** FR-50/AC-54: bundled Chinese content, independent scripts, and whole-item English fallback. */
class ChineseContentTest {
    private val root = File(requireNotNull(System.getProperty("androidProjectRoot")))
    private val assets = File(root, "data/src/main/assets")
    private fun read(path: String) = File(assets, path).readText()
    private fun source(overrides: Map<String, String> = emptyMap()) = AssetSource { path ->
        (overrides[path] ?: File(assets, path).takeIf { it.isFile }?.readText())?.byteInputStream()
    }

    @Test fun everyChinesePackHasAllIdsAndDraftReview() = runBlocking {
        for (tag in listOf("zh-CN", "zh-TW")) {
            val catalog = BundledCatalogAdapter(source(), Dispatchers.Unconfined)
            val cards = (catalog.readCards() as CatalogResult.Loaded).catalog.cards
            for (card in cards) {
                val result = catalog.readExplanation(card.id, LearnerLocale(tag)) as ExplanationResult.Found
                assertFalse("$tag/${card.id} must not silently fall back", result.isFallback)
                assertEquals(tag, result.actual.language)
                assertEquals(EditorialStatus.DRAFT, result.explanation.review.status)
            }
            val quiz = BundledQuizBankAdapter(source(), catalog, Dispatchers.Unconfined)
            val items = (quiz.readBank(LearnerLocale(tag)) as QuizBankResult.Loaded).bank.items
            assertEquals(60, items.size)
            assertTrue(items.all { Regex("[一-鿿]").containsMatchIn(it.prompt) })
            val mission = MissionCatalogAdapter(::read).read(tag)
            assertEquals(5, mission.size)
            assertTrue(mission.all { Regex("[一-鿿]").containsMatchIn(it.prompt) })
            assertEquals(7, ShopTaxonomyAdapter(::read).categoryNames(tag).size)
        }
        assertEquals("便利店", (ShopTaxonomyAdapter(::read).label("zh-CN", "CONVENIENCE_STORE", "CONVENIENCE_STORE_GENERAL") as ShopLabelResult.Found).label.title)
        assertEquals("便利商店", (ShopTaxonomyAdapter(::read).label("zh-TW", "CONVENIENCE_STORE", "CONVENIENCE_STORE_GENERAL") as ShopLabelResult.Found).label.title)
    }

    @Test fun damagedChineseItemsFallBackWholeWhileOtherItemsStayChinese() = runBlocking {
        for (tag in listOf("zh-CN", "zh-TW")) {
            val explanation = JSONObject(read("explanations/$tag.json"))
            explanation.getJSONObject("cards").getJSONObject("g04").put("context", "")
            val catalog = BundledCatalogAdapter(source(mapOf("explanations/$tag.json" to explanation.toString())), Dispatchers.Unconfined)
            val item = catalog.readExplanation(CardId("g04"), LearnerLocale(tag)) as ExplanationResult.Found
            assertTrue(item.isFallback)
            assertEquals("Seaweed rice rolls", item.explanation.meaning)
            assertFalse((catalog.readExplanation(CardId("g05"), LearnerLocale(tag)) as ExplanationResult.Found).isFallback)
            val taxonomy = JSONObject(read("interpret/$tag.json"))
            taxonomy.getJSONObject("descriptions").getJSONObject("CAFE_GENERAL").put("text", "")
            val adapter = ShopTaxonomyAdapter { path -> if (path == "interpret/$tag.json") taxonomy.toString() else read(path) }
            val label = (adapter.label(tag, "CAFE", "CAFE_GENERAL") as ShopLabelResult.Found).label
            assertTrue(label.fallback)
            assertEquals("Café", label.title)
            assertFalse((adapter.label(tag, "BAKERY", "BAKERY_GENERAL") as ShopLabelResult.Found).label.fallback)
            val missions = JSONObject(read("missions/$tag.json"))
            missions.getJSONObject("missions").getJSONObject("cafe").put("meaning", "")
            val missionAdapter = MissionCatalogAdapter { path -> if (path == "missions/$tag.json") missions.toString() else read(path) }
            assertEquals(missionAdapter.read("en").first(), missionAdapter.read(tag).first())
            assertNotEquals(missionAdapter.read("en")[1].prompt, missionAdapter.read(tag)[1].prompt)
        }
    }

    @Test fun damagedChineseQuizFallsBackAsAWholeBank() = runBlocking {
        val catalog = BundledCatalogAdapter(source(), Dispatchers.Unconfined)
        val english = (BundledQuizBankAdapter(source(), catalog, Dispatchers.Unconfined)
            .readBank(LearnerLocale("en")) as QuizBankResult.Loaded).bank
        for (tag in listOf("zh-CN", "zh-TW")) {
            val broken = JSONObject(read("quiz/$tag.json"))
            broken.getJSONArray("items").getJSONObject(0).put("prompt", "")
            val quiz = BundledQuizBankAdapter(source(mapOf("quiz/$tag.json" to broken.toString())), catalog, Dispatchers.Unconfined)
            assertEquals(english, (quiz.readBank(LearnerLocale(tag)) as QuizBankResult.Loaded).bank)
        }
    }

    @Test fun chineseUiContainsEveryTranslatableKeyAndSameFormatArguments() {
        fun resources(path: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(root, path)).documentElement.childNodes.let { nodes ->
            (0 until nodes.length).map { nodes.item(it) }.filter { it.nodeName in listOf("string", "plurals") && it.attributes.getNamedItem("translatable")?.nodeValue != "false" }
                .associate { it.attributes.getNamedItem("name").nodeValue to it.textContent }
        }
        val en = resources("app/src/main/res/values/strings.xml")
        val arguments = Regex("%[0-9]+\\$[ds]")
        for (script in listOf("Hans", "Hant")) {
            val zh = resources("app/src/main/res/values-b+zh+$script/strings.xml")
            assertEquals(script, en.keys, zh.keys)
            en.forEach { (key, text) ->
                assertEquals("$script/$key format arguments", arguments.findAll(text).map { it.value }.toSet(), arguments.findAll(zh.getValue(key)).map { it.value }.toSet())
            }
        }
    }
}
