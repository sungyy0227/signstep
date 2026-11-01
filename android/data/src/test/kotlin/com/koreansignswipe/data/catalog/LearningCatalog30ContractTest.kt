package com.koreansignswipe.data.catalog

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Phase 22: Android owns its 30-card curriculum; the HTML prototype stays independent. */
class LearningCatalog30ContractTest {
    private val assets = File(requireNotNull(System.getProperty("androidProjectRoot")), "data/src/main/assets")
    private fun json(path: String) = JSONObject(File(assets, path).readText())
    private val expected = linkedMapOf(
        "g01" to "커피", "g02" to "빵집", "g03" to "떡볶이", "g04" to "김밥", "g05" to "국수",
        "g06" to "비빔밥", "g07" to "만두", "g08" to "삼겹살", "g21" to "고깃집", "g22" to "치킨",
        "g16" to "편의점", "g17" to "약국", "g23" to "마트", "g11" to "서점", "g19" to "꽃집",
        "g24" to "미용실", "g25" to "세탁소", "g26" to "안경점", "g27" to "병원", "g28" to "은행",
        "g29" to "호텔", "g18" to "게스트하우스", "g30" to "화장실", "g31" to "주차장", "g32" to "입구",
        "g33" to "출구", "g34" to "매표소", "g35" to "안내소", "g36" to "지하철", "g37" to "버스정류장",
    )

    @Test fun threeCategoriesHaveTenCardsAndIdsNeverChangeMeaning() {
        val root = json("catalog/cards.json")
        val cards = root.getJSONArray("cards").let { a -> List(a.length()) { a.getJSONObject(it) } }
        assertEquals(expected, cards.associate { it.getString("id") to it.getString("korean") })
        assertEquals(mapOf("food" to 10, "shops" to 10, "places" to 10), cards.groupingBy { it.getString("category") }.eachCount())
        assertTrue(cards.all { it.getString("location") == "korean-street" })
        val scenes = root.getJSONObject("scenes")
        assertEquals(expected.keys, scenes.keys().asSequence().toSet())
        cards.forEach { card ->
            val id = card.getString("id")
            assertEquals(id, card.getString("photo"))
            assertEquals("scenes/$id.jpg", scenes.getJSONObject(id).getString("path"))
            assertTrue(scenes.getJSONObject(id).getBoolean("fictional"))
            assertTrue(scenes.getJSONObject(id).getString("modification").contains("AI-generated"))
        }
    }

    @Test fun fourDraftPacksAndBanksCoverEveryWordWithoutLeakingTheAnswer() {
        for ((tag, quizPath) in mapOf("en" to "questions.json", "ja" to "questions-ja.json", "zh-CN" to "zh-CN.json", "zh-TW" to "zh-TW.json")) {
            val pack = json("explanations/$tag.json")
            val cards = pack.getJSONObject("cards")
            assertEquals(tag, expected.keys, cards.keys().asSequence().toSet())
            assertEquals(setOf("korean-street"), pack.getJSONObject("locations").keys().asSequence().toSet())
            expected.keys.forEach { id ->
                val item = cards.getJSONObject(id)
                assertTrue("$tag/$id", item.getString("meaning").isNotBlank() && item.getString("context").isNotBlank())
                assertEquals("draft", item.getJSONObject("review").getString("status"))
            }
            val bank = json("quiz/$quizPath").getJSONArray("items")
            assertEquals("$tag needs two clues per card", 60, bank.length())
            val items = List(bank.length()) { bank.getJSONObject(it) }
            assertEquals(60, items.map { it.getString("id") }.toSet().size)
            assertEquals(60, items.map { it.getString("prompt") }.toSet().size)
            assertEquals(expected.keys, items.map { it.getString("cardId") }.toSet())
            expected.forEach { (id, korean) ->
                val pair = items.filter { it.getString("cardId") == id }
                assertEquals(setOf("DEFINITION", "SITUATION"), pair.map { it.getString("type") }.toSet())
                pair.forEach { item ->
                    assertFalse("$tag/${item.getString("id")} leaks its answer", item.getString("prompt").contains(korean))
                    assertEquals("draft", item.getJSONObject("review").getString("status"))
                }
            }
        }
    }
}
