package com.koreansignswipe.domain.model

data class Catalog(
    val categories: List<Category>,
    val cards: List<Card>,
    /** Where each scene photo comes from (SC-07 About this scene). */
    val scenes: Map<AssetId, SceneSource> = emptyMap(),
)

/** A scene's origin: [fictional] AI-generated storefronts are not real businesses; [modification] is what was changed. */
data class SceneSource(val fictional: Boolean, val modification: String)

enum class CatalogFailure { MISSING, MALFORMED, INVALID }

sealed interface CatalogResult {
    data class Loaded(val catalog: Catalog) : CatalogResult
    data class Unavailable(val reason: CatalogFailure) : CatalogResult
}

/** Always says which language was asked for and which one is shown; a fallback replaces the whole item. */
sealed interface ExplanationResult {
    data class Found(
        val requested: LearnerLocale,
        val explanation: LocalizedExplanation,
        val isFallback: Boolean,
    ) : ExplanationResult {
        val actual: LearnerLocale get() = explanation.languageTag
    }

    data class Unavailable(val requested: LearnerLocale, val reason: CatalogFailure) : ExplanationResult
}

sealed interface LabelsResult {
    data class Found(val requested: LearnerLocale, val labels: LocalizedLabels, val isFallback: Boolean) : LabelsResult
    data class Unavailable(val requested: LearnerLocale, val reason: CatalogFailure) : LabelsResult
}
