package com.koreansignswipe.locale

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.fixtures.FixtureCatalog
import kotlinx.coroutines.CompletableDeferred

/** The fixture catalog with a Japanese meaning ("意味 …") for `ja`, and a gate that can hold Japanese reads back. */
class LanguageAwareCatalog(private val base: FixtureCatalog = FixtureCatalog()) : CatalogPort by base {
    var japaneseGate: CompletableDeferred<Unit>? = null

    override suspend fun readExplanation(cardId: CardId, locale: LearnerLocale): ExplanationResult {
        val found = base.readExplanation(cardId, locale) as? ExplanationResult.Found ?: return base.readExplanation(cardId, locale)
        if (locale.language != "ja") return found
        japaneseGate?.await()
        return found.copy(explanation = found.explanation.copy(languageTag = locale, meaning = "意味 " + found.explanation.meaning), isFallback = false)
    }
}
