package com.koreansignswipe.domain.model

/** SC-11 modes: any word with a question (new ones included), words still learning that were missed, or one deck. */
enum class QuizMode { RANDOM, MISTAKE, CATEGORY }

enum class QuizItemType { DEFINITION, SITUATION }

/** When an answer is saved: on the tap (INSTANT) or after Check answer (CHECK). A preference, kept by Reset. */
enum class QuizGrading { INSTANT, CHECK }

/** One localized clue for one card. The prompt never contains the Korean answer. */
data class QuizItem(
    val id: String,
    val cardId: CardId,
    val type: QuizItemType,
    val prompt: String,
    val review: EditorialStatus,
)

/** Clues plus card pairs a learner could reasonably pick for each other's clues; those never meet as options. */
data class QuizBank(val items: List<QuizItem>, val confusable: List<Pair<CardId, CardId>>) {
    fun itemsFor(cardId: CardId): List<QuizItem> = items.filter { it.cardId == cardId }

    fun isConfusable(a: CardId, b: CardId): Boolean = confusable.any { (x, y) -> (x == a && y == b) || (x == b && y == a) }
}

/** One question of a quiz: four distinct cards, the answer at [answerIndex]. */
data class QuizQuestion(
    val itemId: String,
    val cardId: CardId,
    val type: QuizItemType,
    val prompt: String,
    val optionIds: List<CardId>,
    val answerIndex: Int,
)

/** A built quiz; [shortfall] is how many of the requested questions could not be made. */
data class QuizPlan(val questions: List<QuizQuestion>, val shortfall: Int)

sealed interface QuizBankResult {
    data class Loaded(val bank: QuizBank) : QuizBankResult
    data class Unavailable(val reason: CatalogFailure) : QuizBankResult
}
