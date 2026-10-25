package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.Catalog
import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.CategoryLabel
import com.koreansignswipe.domain.model.EditorialStatus
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.LocalizedExplanation
import com.koreansignswipe.domain.model.LocalizedLabels
import com.koreansignswipe.domain.model.ReviewMetadata
import com.koreansignswipe.domain.model.SceneSource
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort

/** The 20 fixture cards with English labels and synthetic explanations, no audio; [failure] makes the catalog unreadable. */
class FixtureCatalog(var failure: CatalogFailure? = null) : CatalogPort {
    override suspend fun readCards(): CatalogResult =
        failure?.let { CatalogResult.Unavailable(it) } ?: CatalogResult.Loaded(Catalog(FixtureCards.categories, FixtureCards.all,
            FixtureCards.all.associate { it.photoAssetId to SceneSource(fictional = true, modification = SCENE_MODIFICATION) }))

    /** Synthetic English explanation "Meaning of <Korean>" / "Context of <Korean>"; [missingExplanations] are unreadable. */
    override suspend fun readExplanation(cardId: CardId, locale: LearnerLocale): ExplanationResult {
        val card = FixtureCards.all.firstOrNull { it.id == cardId }
        if (card == null || cardId in missingExplanations) return ExplanationResult.Unavailable(locale, CatalogFailure.MISSING)
        return ExplanationResult.Found(locale, LocalizedExplanation(cardId, LearnerLocale("en"), "Meaning of ${card.koreanText}",
            "Context of ${card.koreanText}", 1, 1, ReviewMetadata(EditorialStatus.DRAFT)), isFallback = locale.language != "en")
    }

    var missingExplanations: Set<CardId> = emptySet()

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

    companion object {
        /** The edit note every prototype scene carries in assets/photo-credits.json. */
        const val SCENE_MODIFICATION = "JPEG encoding only; no cropping or text retouching."
    }
}
