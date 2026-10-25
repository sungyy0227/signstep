package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.QuizBank
import com.koreansignswipe.domain.model.QuizMode
import com.koreansignswipe.domain.model.QuizPlan
import com.koreansignswipe.domain.model.QuizQuestion
import kotlin.random.Random

private const val OPTIONS = 4

/**
 * Wrong options for one answer (MCQ-04/05/08), as the prototype's `pickDistractors`: a different word with a
 * different meaning that is not confusable with the answer; same-category words first, then other decks.
 * Null when three such distinct words cannot be found.
 */
object DistractorPolicy {
    fun pick(answer: Card, cards: List<Card>, bank: QuizBank, meanings: Map<CardId, String>, random: Random): List<Card>? {
        val pool = pool(answer, cards, bank, meanings)
        val ordered = pool.filter { it.categoryId == answer.categoryId }.shuffled(random) + pool.filter { it.categoryId != answer.categoryId }.shuffled(random)
        val picked = mutableListOf<Card>()
        for (card in ordered) {
            if (picked.size == OPTIONS - 1) break
            if (picked.none { it.koreanText == card.koreanText }) picked += card
        }
        return picked.takeIf { it.size == OPTIONS - 1 }
    }

    internal fun pool(answer: Card, cards: List<Card>, bank: QuizBank, meanings: Map<CardId, String>): List<Card> = cards.filter { other ->
        other.id != answer.id && other.koreanText != answer.koreanText && !bank.isConfusable(answer.id, other.id) &&
            (meanings[other.id] == null || meanings[other.id] != meanings[answer.id])
    }
}

/**
 * Which cards a quiz may ask (MCQ-01..03, 07) and the quiz itself: one question per card (MCQ-06), a random
 * clue of that card, the answer at a random position. Cards that cannot get three wrong options are left out.
 */
object QuizSelectionPolicy {
    const val DEFAULT_LENGTH = 10

    fun candidates(
        mode: QuizMode,
        category: CategoryId?,
        cards: List<Card>,
        records: Map<CardId, LearningRecord>,
        bank: QuizBank,
        meanings: Map<CardId, String>,
    ): List<CardId> = cards.filter { card ->
        val record = records[card.id]
        bank.itemsFor(card.id).isNotEmpty() &&
            when (mode) {
                QuizMode.RANDOM -> true
                QuizMode.MISTAKE -> record != null && record.isReview && record.everMissed
                QuizMode.CATEGORY -> card.categoryId == category
            } &&
            DistractorPolicy.pool(card, cards, bank, meanings).map { it.koreanText }.toSet().size >= OPTIONS - 1
    }.map { it.id }

    fun build(
        mode: QuizMode,
        category: CategoryId?,
        cards: List<Card>,
        records: Map<CardId, LearningRecord>,
        bank: QuizBank,
        meanings: Map<CardId, String>,
        random: Random,
        length: Int = DEFAULT_LENGTH,
    ): QuizPlan {
        val byId = cards.associateBy { it.id }
        val questions = mutableListOf<QuizQuestion>()
        for (id in candidates(mode, category, cards, records, bank, meanings).shuffled(random)) {
            if (questions.size == length) break
            val card = byId.getValue(id)
            val distractors = DistractorPolicy.pick(card, cards, bank, meanings, random) ?: continue
            val items = bank.itemsFor(id)
            val item = items[random.nextInt(items.size)]
            val answerIndex = random.nextInt(OPTIONS)
            val options = distractors.map { it.id }.toMutableList().apply { add(answerIndex, id) }
            questions += QuizQuestion(item.id, id, item.type, item.prompt, options, answerIndex)
        }
        return QuizPlan(questions, (length - questions.size).coerceAtLeast(0))
    }
}

/** Grading only; the level change is the AnswerQuiz command's (MCQ-11). */
object QuizGrader {
    fun chosen(question: QuizQuestion, choice: Int): CardId? = question.optionIds.getOrNull(choice)

    fun isCorrect(question: QuizQuestion, choice: Int): Boolean = choice == question.answerIndex
}
