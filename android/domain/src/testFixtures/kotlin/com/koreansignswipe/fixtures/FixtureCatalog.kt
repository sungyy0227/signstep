package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.Catalog
import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CategoryLabel
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.LocalizedLabels
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort

/** The 20 fixture cards with English labels, no explanations or audio; [failure] makes the catalog unreadable. */
class FixtureCatalog(var failure: CatalogFailure? = null) : CatalogPort {
    override suspend fun readCards(): CatalogResult =
        failure?.let { CatalogResult.Unavailable(it) } ?: CatalogResult.Loaded(Catalog(FixtureCards.categories, FixtureCards.all))

    override suspend fun readExplanation(cardId: CardId, locale: LearnerLocale): ExplanationResult =
        ExplanationResult.Unavailable(locale, CatalogFailure.MISSING)

    /** English category names of the prototype; location labels are their ids. */
    override suspend fun readLabels(locale: LearnerLocale): LabelsResult = LabelsResult.Found(locale, LocalizedLabels(
        LearnerLocale("en"),
        mapOf(
            FixtureCards.FOOD to CategoryLabel("Food & cafés", "Order something delicious, wherever you wander."),
            FixtureCards.SHOPS to CategoryLabel("Shops & daily life", "Little discoveries along Korean streets."),
            FixtureCards.PLACES to CategoryLabel("Culture & stays", "Stay a little longer. Try something new."),
        ),
        FixtureCards.all.associate { it.locationId to it.locationId.value },
    ), isFallback = locale.language != "en")

    override suspend fun availableAudio(voiceId: VoiceId, cardId: CardId): AudioAvailability = AudioAvailability.Missing
}
