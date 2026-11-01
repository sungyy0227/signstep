package com.koreansignswipe.data.interpret

import com.koreansignswipe.domain.model.ShopLabel
import com.koreansignswipe.domain.model.ShopLabelResult
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** IN-05: the bundled words and the server's taxonomy are one contract; FR-39 and the ja fallback rule. */
class ShopTaxonomyAdapterTest {
    private val project = File(requireNotNull(System.getProperty("androidProjectRoot")))
    private val assets = File(project, "data/src/main/assets")
    private val server = JSONObject(File(project, "../server/src/taxonomy.json").readText())

    private fun adapter(override: (String) -> String? = { null }) =
        ShopTaxonomyAdapter { path -> override(path) ?: File(assets, path).readText() }

    @Test
    fun bundledTextMatchesTheServerTaxonomyInEveryLanguage() {
        val categories = server.getJSONArray("categories").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("id") } }
        val descriptions = server.getJSONArray("descriptions").let { a ->
            (0 until a.length()).associate { a.getJSONObject(it).getString("id") to a.getJSONObject(it).getString("category") }
        }
        for (tag in listOf("en", "ja", "zh-CN", "zh-TW")) {
            val pack = JSONObject(File(assets, "interpret/$tag.json").readText())
            assertEquals("$tag version", server.getString("version"), pack.getString("taxonomyVersion"))
            assertEquals("$tag categories", categories.toSet(), pack.getJSONObject("categories").keys().asSequence().toSet())
            val texts = pack.getJSONObject("descriptions")
            assertEquals("$tag descriptions", descriptions.keys, texts.keys().asSequence().toSet())
            descriptions.forEach { (id, category) ->
                assertEquals("$tag/$id category", category, texts.getJSONObject(id).getString("category"))
                assertTrue("$tag/$id text", texts.getJSONObject(id).getString("text").isNotBlank())
                assertTrue("$tag/$id title", texts.getJSONObject(id).optString("title").isNotBlank())
            }
        }
    }

    @Test
    fun labelsComeFromTheAppLanguageWithTheSameIds() = runBlocking {
        val taxonomy = adapter()
        assertEquals("shop-taxonomy-v1", taxonomy.version())
        val en = (taxonomy.label("en", "RESTAURANT", "KOREAN_PORRIDGE") as ShopLabelResult.Found).label
        val ja = (taxonomy.label("ja", "RESTAURANT", "KOREAN_PORRIDGE") as ShopLabelResult.Found).label
        assertEquals("Restaurant", en.category)
        assertEquals("飲食店", ja.category)
        assertEquals("Korean porridge restaurant", en.title)
        assertEquals("韓国粥（チュク）の専門店", ja.title)
        assertTrue(en.description.contains("porridge"))
        assertFalse(ja.fallback)
        assertEquals(7, taxonomy.categoryNames("ja").size)
    }

    @Test
    fun aDamagedJapaneseItemFallsBackWholeToEnglish() = runBlocking {
        val broken = adapter { path ->
            if (path == "interpret/ja.json")
                File(assets, path).readText().replace("\"text\": \"かぼちゃ粥", "\"text\": \"\", \"x\": \"")
            else null
        }
        val label = (broken.label("ja", "RESTAURANT", "KOREAN_PORRIDGE") as ShopLabelResult.Found).label
        assertEquals(ShopLabel("Restaurant", "Korean porridge restaurant", label.description, true), label)
        assertTrue(label.description.contains("porridge"))
        val other = (broken.label("ja", "CAFE", "CAFE_GENERAL") as ShopLabelResult.Found).label
        assertFalse("other items stay Japanese", other.fallback)
    }

    @Test
    fun aJapaneseItemWithoutATitleFallsBackWholeToEnglish() = runBlocking {
        val untitled = adapter { path ->
            if (path == "interpret/ja.json")
                File(assets, path).readText().replace("\"title\": \"韓国粥（チュク）の専門店\"", "\"title\": \"\"")
            else null
        }
        val label = (untitled.label("ja", "RESTAURANT", "KOREAN_PORRIDGE") as ShopLabelResult.Found).label
        assertEquals("Korean porridge restaurant" to true, label.title to label.fallback)
    }

    @Test
    fun unknownIdsOrWrongCombinationsAreNeverShown() = runBlocking {
        val taxonomy = adapter()
        assertEquals(ShopLabelResult.Unknown, taxonomy.label("en", "CAFE", "KOREAN_BBQ"))
        assertEquals(ShopLabelResult.Unknown, taxonomy.label("en", "RESTAURANT", "LATTE_ART"))
        assertEquals(ShopLabelResult.Unknown, taxonomy.label("en", "NIGHTCLUB", "CAFE_GENERAL"))
    }

    @Test
    fun aMismatchedEnglishPackFailsClosed() = runBlocking {
        val old = adapter { path ->
            if (path == "interpret/en.json") File(assets, path).readText().replace("shop-taxonomy-v1", "shop-taxonomy-v0") else null
        }
        assertNull(old.version())
        assertEquals(ShopLabelResult.Unknown, old.label("en", "CAFE", "CAFE_GENERAL"))
    }
}
