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
 * `assets/quiz/questions.json`, extracted from the prototype's `src/quiz-bank.js` (English; Japanese clues
 * arrive in Phase 17). A bank that fails [QuizBankValidator] is unavailable as a whole, never partly used.
 */
class BundledQuizBankAdapter(
    private val assets: AssetSource,
    private val catalog: CatalogPort,
    private val dispatcher: CoroutineDispatcher,
) : QuizBankPort {
    override suspend fun readBank(locale: LearnerLocale): QuizBankResult {
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards
            ?: return QuizBankResult.Unavailable(CatalogFailure.INVALID)
        val text = withContext(dispatcher) { assets.open(QUESTIONS)?.use { it.readBytes().toString(Charsets.UTF_8) } }
            ?: return QuizBankResult.Unavailable(CatalogFailure.MISSING)
        val bank = try {
            parse(JSONObject(text))
        } catch (_: JSONException) {
            return QuizBankResult.Unavailable(CatalogFailure.MALFORMED)
        } catch (_: IllegalArgumentException) { // unknown clue type or a pair that is not two ids
            return QuizBankResult.Unavailable(CatalogFailure.INVALID)
        }
        return if (QuizBankValidator.errors(bank, cards).isEmpty()) QuizBankResult.Loaded(bank) else QuizBankResult.Unavailable(CatalogFailure.INVALID)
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

    private companion object {
        const val QUESTIONS = "quiz/questions.json"
    }
}

/** The prototype's `validateBank`: linked cards, known types, unique ids, English clues without Hangul, known confusable pairs. */
object QuizBankValidator {
    private val HANGUL = Regex("[가-힣]")

    fun errors(bank: QuizBank, cards: List<Card>): List<String> = buildList {
        val ids = cards.map { it.id }.toSet()
        val seen = mutableSetOf<String>()
        bank.items.forEach { item ->
            if (!seen.add(item.id)) add("${item.id}: duplicate id")
            if (item.cardId !in ids) add("${item.id}: unknown card")
            if (item.prompt.isBlank() || HANGUL.containsMatchIn(item.prompt)) add("${item.id}: prompt must be English without Korean")
        }
        bank.confusable.forEach { (a, b) -> if (a !in ids || b !in ids) add("confusable $a/$b: unknown card") }
        if (cards.map { it.koreanText }.toSet().size != cards.size) add("two cards share a Korean word")
    }
}
