package com.koreansignswipe.data.catalog

import com.koreansignswipe.domain.model.*

/** Select one complete, current item. Never combine fields across languages. */
object ExplanationResolver {
    fun resolve(card: Card, requested: LearnerLocale, candidates: List<LocalizedExplanation>): ExplanationResult =
        candidates.firstOrNull {
            it.cardId == card.id && it.sourceMeaningRevision == card.meaningRevision &&
                it.meaning.isNotBlank() && it.context.isNotBlank()
        }?.let { ExplanationResult.Found(requested, it, it.languageTag.language != requested.language) }
            ?: ExplanationResult.Unavailable(requested, CatalogFailure.INVALID)
}
