package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.EditorialStatus
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.QuizBank
import com.koreansignswipe.domain.model.QuizBankResult
import com.koreansignswipe.domain.model.QuizItem
import com.koreansignswipe.domain.model.QuizItemType
import com.koreansignswipe.domain.port.QuizBankPort

/** The prototype's clues (src/quiz-bank.js): one definition and one situation per card, and its confusable pairs. */
class FixtureQuizBank(var failure: CatalogFailure? = null, private val bank: QuizBank = BANK) : QuizBankPort {
    override suspend fun readBank(locale: LearnerLocale): QuizBankResult =
        failure?.let { QuizBankResult.Unavailable(it) } ?: QuizBankResult.Loaded(bank)

    companion object {
        private val prompts = mapOf(
            "g01" to ("A drink made from roasted beans, served at cafés." to "You need a caffeine boost before a long day of sightseeing."),
            "g02" to ("A shop that bakes and sells bread." to "You want a fresh croissant for breakfast."),
            "g03" to ("Chewy rice cakes cooked in a spicy red sauce." to "A friend wants to try a spicy street snack made with rice cakes."),
            "g04" to ("Rice and fillings rolled in seaweed and cut into slices." to "You want a cheap rolled lunch you can eat on the train."),
            "g05" to ("Long strands made from flour, served in soup or cold." to "You are craving a warm bowl of noodle soup."),
            "g06" to ("A bowl of rice topped with vegetables that you stir together before eating." to "In Jeonju you want to try the city’s famous mixed rice bowl."),
            "g07" to ("Small parcels of dough filled with meat or vegetables." to "You want some steamed dumplings as a quick snack."),
            "g08" to ("A thick cut of pork you grill at the table." to "Your group wants Korean barbecue with grilled pork belly."),
            "g09" to ("A quiet place to sit and drink tea." to "You want to try traditional Korean tea in Insadong."),
            "g10" to ("A restaurant serving sliced raw fish." to "At a seaside market you want to eat fresh raw fish."),
            "g11" to ("A shop that sells books." to "You are looking for a travel guide or a novel to read."),
            "g12" to ("A small shop with decorative items, stationery and cute goods." to "You want to browse cute stationery and small home decor."),
            "g13" to ("Keepsakes you buy to remember a trip." to "Before flying home, you want keychains and magnets from Jeju."),
            "g14" to ("A studio where your portrait is taken." to "You need a passport photo taken."),
            "g15" to ("A shop that lends traditional Korean clothing for the day." to "You want to wear traditional clothing while visiting a palace."),
            "g16" to ("A small 24-hour shop for snacks, drinks and essentials." to "It is midnight and you need a bottle of water and a snack."),
            "g17" to ("A place where a pharmacist sells medicine." to "You have a headache and want to ask a pharmacist for advice."),
            "g18" to ("Small, budget-friendly lodging for travelers." to "You need a cheap place to sleep and meet other travelers."),
            "g19" to ("A shop selling flowers and bouquets." to "You want to buy a bouquet for a friend’s birthday."),
            "g20" to ("A studio where people make handmade items." to "You want to join a class and make your own pottery."),
        )

        val BANK = QuizBank(
            items = prompts.flatMap { (id, pair) ->
                listOf(
                    QuizItem("$id-def", CardId(id), QuizItemType.DEFINITION, pair.first, EditorialStatus.DRAFT),
                    QuizItem("$id-sit", CardId(id), QuizItemType.SITUATION, pair.second, EditorialStatus.DRAFT),
                )
            },
            confusable = listOf(CardId("g01") to CardId("g09"), CardId("g12") to CardId("g13"), CardId("g12") to CardId("g20")),
        )

        /** Distinct English meanings per card, as the language pack supplies them. */
        val MEANINGS: Map<CardId, String> = FixtureCards.all.associate { it.id to "Meaning of ${it.koreanText}" }
    }
}
