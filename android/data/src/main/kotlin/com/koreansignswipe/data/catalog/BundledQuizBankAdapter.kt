package com.koreansignswipe.data.catalog

import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.EditorialStatus
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.QuizBank
import com.koreansignswipe.domain.model.QuizBankResult
import com.koreansignswipe.domain.model.QuizItem
import com.koreansignswipe.domain.model.QuizItemType
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.QuizBankPort
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Registry-selected bundled English/Japanese quiz packs. A bank that fails [QuizBankValidator] is unavailable as a whole, never partly used.
 */
class BundledQuizBankAdapter(
    private val assets: AssetSource,
    private val catalog: CatalogPort,
    private val dispatcher: CoroutineDispatcher,
) : QuizBankPort {
    override suspend fun readBank(locale: LearnerLocale): QuizBankResult {
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards
            ?: return QuizBankResult.Unavailable(CatalogFailure.INVALID)
        return withContext(dispatcher) {
            val registry = try {
                assets.open("catalog/languages.json")?.use { JSONObject(it.readBytes().toString(Charsets.UTF_8)) }
            } catch (_: JSONException) { null } ?: return@withContext QuizBankResult.Unavailable(CatalogFailure.MALFORMED)
            val entries = registry.optJSONArray("languages") ?: return@withContext QuizBankResult.Unavailable(CatalogFailure.MALFORMED)
            val paths = (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
                .associate { it.optString("tag") to it.optString("quizPack") }
            var failure = CatalogFailure.MISSING
            for (tag in listOf(locale.language, registry.optString("fallback", "en")).distinct()) {
                val path = paths[tag]?.takeIf { it.isNotBlank() } ?: continue
                val text = assets.open(path)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: continue
                val bank = try {
                    val root = JSONObject(text)
                    if (root.getString("languageTag") != tag) { failure = CatalogFailure.INVALID; continue }
                    parse(root)
                } catch (_: JSONException) { failure = CatalogFailure.MALFORMED; continue }
                  catch (_: IllegalArgumentException) { failure = CatalogFailure.INVALID; continue }
                if (QuizBankValidator.errors(bank, cards).isEmpty() &&
                    cards.all { card -> QuizItemType.entries.all { type -> bank.items.any { it.cardId == card.id && it.type == type } } }) {
                    return@withContext QuizBankResult.Loaded(bank)
                }
                failure = CatalogFailure.INVALID
            }
            QuizBankResult.Unavailable(failure)
        }
    }

    private fun parse(root: JSONObject): QuizBank {
        val items = root.getJSONArray("items").let { list ->
            List(list.length()) { i ->
                val item = list.getJSONObject(i)
                QuizItem(item.getString("id"), CardId(item.getString("cardId")), QuizItemType.valueOf(item.getString("type")), item.getString("prompt"),
                    if (item.getJSONObject("review").getString("status") == "approved") EditorialStatus.APPROVED else EditorialStatus.DRAFT)
            }
        }
        val pairs = root.getJSONArray("confusable").let { list -> List(list.length()) { list.getJSONArray(it).strings() } }
        return QuizBank(items, pairs.map { require(it.size == 2) { "a confusable pair needs two ids" }; CardId(it[0]) to CardId(it[1]) })
    }

    private fun JSONArray.strings(): List<String> = List(length()) { getString(it) }

}

/** The prototype's `validateBank`: linked cards, known types, unique ids, localized clues without Hangul, known confusable pairs. */
object QuizBankValidator {
    private val HANGUL = Regex("[가-힣]")

    fun errors(bank: QuizBank, cards: List<Card>): List<String> = buildList {
        val ids = cards.map { it.id }.toSet()
        val seen = mutableSetOf<String>()
        bank.items.forEach { item ->
            if (!seen.add(item.id)) add("${item.id}: duplicate id")
            if (item.cardId !in ids) add("${item.id}: unknown card")
            if (item.prompt.isBlank() || HANGUL.containsMatchIn(item.prompt)) add("${item.id}: prompt must be nonblank without the Korean answer")
        }
        bank.confusable.forEach { (a, b) -> if (a !in ids || b !in ids) add("confusable $a/$b: unknown card") }
        if (cards.map { it.koreanText }.toSet().size != cards.size) add("two cards share a Korean word")
    }
}
