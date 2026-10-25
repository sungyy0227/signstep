package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.QuizMode
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureQuizBank
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SRS 5.6 / MCQ-01..08 from the prototype's `src/mcq.js`. */
class QuizPolicyTest {
    private val cards = FixtureCards.all
    private val bank = FixtureQuizBank.BANK
    private val meanings = FixtureQuizBank.MEANINGS
    private fun rec(raw: String, level: Int, missed: Boolean) = CardId(raw) to LearningRecord(CardId(raw), level, 0L, 0L, 0, if (missed) 1 else 0, missed)
    private fun card(raw: String): Card = cards.first { it.id.value == raw }

    @Test fun randomIncludesUnlearned() { // MCQ-01
        assertEquals(20, QuizSelectionPolicy.candidates(QuizMode.RANDOM, null, cards, emptyMap(), bank, meanings).size)
        val noClue = bank.copy(items = bank.items.filter { it.cardId != CardId("g05") })
        assertFalse("a card without a clue is never asked", CardId("g05") in QuizSelectionPolicy.candidates(QuizMode.RANDOM, null, cards, emptyMap(), noClue, meanings))
    }

    @Test fun mistakeNeedsLevelOneTwoAndMissedBefore() { // MCQ-02
        val records = mapOf(rec("g01", 1, true), rec("g02", 2, true), rec("g03", 2, false), rec("g04", 3, true), rec("g05", 5, true))
        assertEquals(listOf("g01", "g02"), QuizSelectionPolicy.candidates(QuizMode.MISTAKE, null, cards, records, bank, meanings).map { it.value })
    }

    @Test fun categoryCountsPerCategory() { // MCQ-03
        val counts = FixtureCards.categories.map { QuizSelectionPolicy.candidates(QuizMode.CATEGORY, it.id, cards, emptyMap(), bank, meanings).size }
        assertEquals(listOf(10, 7, 3), counts)
    }

    @Test fun optionsAreFourDistinctWithOneAnswer() { // MCQ-04
        val plan = QuizSelectionPolicy.build(QuizMode.RANDOM, null, cards, emptyMap(), bank, meanings, Random(7))
        assertEquals(10, plan.questions.size)
        val positions = mutableSetOf<Int>()
        plan.questions.forEach { q ->
            assertEquals(4, q.optionIds.toSet().size)
            assertEquals(q.cardId, q.optionIds[q.answerIndex])
            assertEquals(1, q.optionIds.count { it == q.cardId })
            assertFalse("no clue shows its Korean answer", q.prompt.any { it in '가'..'힣' })
            positions += q.answerIndex
        }
        assertTrue("the answer moves around", positions.size > 1)
    }

    @Test fun confusablePairsNeverShareOptions() { // MCQ-05
        repeat(30) { seed ->
            QuizSelectionPolicy.build(QuizMode.RANDOM, null, cards, emptyMap(), bank, meanings, Random(seed), length = 20).questions.forEach { q ->
                q.optionIds.forEach { option -> assertFalse("$q", option != q.cardId && bank.isConfusable(q.cardId, option)) }
            }
        }
    }

    @Test fun sameCategoryDistractorsComeFirst() { // MCQ-08 order
        repeat(10) { seed ->
            val picked = DistractorPolicy.pick(card("g11"), cards, bank, meanings, Random(seed))!!
            assertTrue("shops has six other cards", picked.all { it.categoryId == FixtureCards.SHOPS })
        }
        val placesOnly = DistractorPolicy.pick(card("g15"), cards, bank, meanings, Random(1))!!
        assertEquals("culture has only two others, the third comes from elsewhere",
            2, placesOnly.count { it.categoryId == FixtureCards.PLACES })
    }

    @Test fun noValidOptionsSkipsQuestion() { // MCQ-08
        val three = cards.filter { it.categoryId == FixtureCards.PLACES }
        assertNull(DistractorPolicy.pick(card("g15"), three, bank, meanings, Random(1)))
        assertTrue(QuizSelectionPolicy.candidates(QuizMode.RANDOM, null, three, emptyMap(), bank, meanings).isEmpty())
        val sameMeaning = meanings + (CardId("g18") to "Meaning of 한복대여") + (CardId("g20") to "Meaning of 한복대여")
        val four = three + card("g01")
        assertNull("words with the same meaning are not distractors", DistractorPolicy.pick(card("g15"), four, bank, sameMeaning, Random(1)))
    }

    @Test fun oneQuestionPerCardPerQuiz() { // MCQ-06
        val plan = QuizSelectionPolicy.build(QuizMode.RANDOM, null, cards, emptyMap(), bank, meanings, Random(3), length = 20)
        assertEquals(20, plan.questions.size)
        assertEquals(20, plan.questions.map { it.cardId }.toSet().size)
    }

    @Test fun shortPoolReportsAvailableCount() { // MCQ-07
        val plan = QuizSelectionPolicy.build(QuizMode.CATEGORY, FixtureCards.PLACES, cards, emptyMap(), bank, meanings, Random(1))
        assertEquals(3, plan.questions.size)
        assertEquals(7, plan.shortfall)
        val none = QuizSelectionPolicy.build(QuizMode.MISTAKE, null, cards, emptyMap(), bank, meanings, Random(1))
        assertTrue(none.questions.isEmpty())
    }

    @Test fun graderNeedsAValidChoice() {
        val q = QuizSelectionPolicy.build(QuizMode.RANDOM, null, cards, emptyMap(), bank, meanings, Random(5)).questions.first()
        assertTrue(QuizGrader.isCorrect(q, q.answerIndex))
        assertFalse(QuizGrader.isCorrect(q, (q.answerIndex + 1) % 4))
        assertNull(QuizGrader.chosen(q, 4))
        assertEquals(q.cardId, QuizGrader.chosen(q, q.answerIndex))
    }

}
