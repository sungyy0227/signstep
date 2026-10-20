package com.koreansignswipe.domain.model

/**
 * One street sign. Language independent: meaning/context/labels come from language packs.
 * [meaningRevision] changes when the intended Korean meaning changes, so stale packs are detectable.
 */
data class Card(
    val id: CardId,
    val categoryId: CategoryId,
    val koreanText: String,
    val photoAssetId: AssetId,
    val locationId: LocationId,
    val meaningRevision: Int = 1,
)

data class Category(
    val id: CategoryId,
    val photoAssetId: AssetId,
)

enum class EditorialStatus { DRAFT, APPROVED }

data class ReviewMetadata(
    val status: EditorialStatus,
    val reviewerId: String? = null,
    val reviewedAt: String? = null,
)

data class LocalizedExplanation(
    val cardId: CardId,
    val languageTag: LearnerLocale,
    val meaning: String,
    val context: String,
    val revision: Int,
    val sourceMeaningRevision: Int,
    val review: ReviewMetadata,
)

data class CategoryLabel(val name: String, val hint: String)

/** Category and location display text of one language pack. */
data class LocalizedLabels(
    val languageTag: LearnerLocale,
    val categories: Map<CategoryId, CategoryLabel>,
    val locations: Map<LocationId, String>,
)
