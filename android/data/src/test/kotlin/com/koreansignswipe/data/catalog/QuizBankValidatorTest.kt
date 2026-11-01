package com.koreansignswipe.data.catalog

import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.QuizBankResult
import com.koreansignswipe.fixtures.FixtureQuizBank
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bundled clues (AC-31): every clue links to a card, has a known type and is English without the Korean answer. */
class QuizBankValidatorTest {
    private val androidRoot = File(requireNotNull(System.getProperty("androidProjectRoot")))
    private val assetsDir = File(androidRoot, "data/src/main/assets")
    private val raw = File(assetsDir, "quiz/questions.json").readText()

    private fun adapter(text: String? = raw) = BundledQuizBankAdapter(AssetSource { path ->
        if (path == "quiz/questions.json") text?.byteInputStream() else File(assetsDir, path).takeIf { it.isFile }?.inputStream()
    }, BundledCatalogAdapter(AssetSource { path -> File(assetsDir, path).takeIf { it.isFile }?.inputStream() }, Dispatchers.Unconfined), Dispatchers.Unconfined)

    private fun read(text: String? = raw) = runBlocking { adapter(text).readBank(LearnerLocale("en")) }

    @Test fun bundledBankMatchesTheAndroidCurriculum() {
        val loaded = read() as? QuizBankResult.Loaded ?: error("must load: ${read()}")
        val cards = JSONObject(File(assetsDir, "catalog/cards.json").readText()).getJSONArray("cards")
        assertEquals(List(cards.length()) { cards.getJSONObject(it).getString("id") }.toSet(), loaded.bank.items.map { it.cardId.value }.toSet())
        val source = JSONObject(raw).getJSONObject("source")
        assertEquals("android/data/src/main/assets/catalog/cards.json", source.getString("file"))
        assertEquals("phase-22", source.getString("revision"))
        assertEquals(60, loaded.bank.items.size)
    }

    @Test fun damagedBankIsUnavailableNeverPartial() {
        fun damaged(change: JSONObject.() -> Unit) = read(JSONObject(raw).apply(change).toString())
        fun firstItem(json: JSONObject) = json.getJSONArray("items").getJSONObject(0)
        assertEquals(QuizBankResult.Unavailable(CatalogFailure.MISSING), read(null))
        assertEquals(QuizBankResult.Unavailable(CatalogFailure.MALFORMED), read("{"))
        listOf<JSONObject.() -> Unit>(
            { firstItem(this).put("cardId", "g99") },
            { firstItem(this).put("type", "RIDDLE") },
            { firstItem(this).put("prompt", "커피 shop") },
            { firstItem(this).put("prompt", " ") },
            { getJSONArray("items").put(JSONObject(firstItem(this).toString())) },
            { getJSONArray("confusable").put(JSONArray().put("g01").put("g77")) },
        ).forEach { change ->
            assertEquals(CatalogFailure.INVALID, (damaged(change) as? QuizBankResult.Unavailable)?.reason)
        }
        assertTrue(QuizBankValidator.errors(FixtureQuizBank.BANK, com.koreansignswipe.fixtures.FixtureCards.all).isEmpty())
    }
}
