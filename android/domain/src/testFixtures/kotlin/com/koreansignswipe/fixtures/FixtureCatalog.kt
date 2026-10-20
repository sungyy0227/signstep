package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.Catalog
import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort

/** The 20 fixture cards without language packs or audio; [failure] makes the catalog unreadable. */
class FixtureCatalog(var failure: CatalogFailure? = null) : CatalogPort {
    override suspend fun readCards(): CatalogResult =
        failure?.let { CatalogResult.Unavailable(it) } ?: CatalogResult.Loaded(Catalog(FixtureCards.categories, FixtureCards.all))

    override suspend fun readExplanation(cardId: CardId, locale: LearnerLocale): ExplanationResult =
        ExplanationResult.Unavailable(locale, CatalogFailure.MISSING)

    override suspend fun readLabels(locale: LearnerLocale): LabelsResult = LabelsResult.Unavailable(locale, CatalogFailure.MISSING)

    override suspend fun availableAudio(voiceId: VoiceId, cardId: CardId): AudioAvailability = AudioAvailability.Missing
}
