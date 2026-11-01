package com.koreansignswipe.domain.model

/** The IDs the sign interpreter answered with; the words shown come from bundled text for these IDs. */
enum class InterpretStatus {
    IDENTIFIED,
    UNSUPPORTED,
    INSUFFICIENT,
}

enum class DescriptionLevel {
    GENERAL,
    SPECIFIC,
}

data class ShopInterpretation(
    val requestId: String,
    val status: InterpretStatus,
    val categoryId: String?,
    val descriptionId: String?,
    val level: DescriptionLevel?,
    val taxonomyVersion: String,
    val modelVersion: String,
)

/** FR-42: one interpreted shop kept on this device, with when it was saved. */
data class SavedShop(val interpretation: ShopInterpretation, val savedAtMs: Long)

/** Errors reuse the field mission's codes: the same server, access token and network rules apply. */
sealed interface InterpretResult {
    data class Success(val interpretation: ShopInterpretation) : InterpretResult

    data class Error(
        val code: MissionError,
        val retryable: Boolean = false,
        val retryAfterSeconds: Int = 0,
        val balance: CreditBalance? = null,
    ) : InterpretResult
}

/**
 * Bundled words for one result: the broad [category], a short [title] for the described kind of shop and its
 * [description]. [fallback] is true when the app language's item was unusable and English is shown.
 */
data class ShopLabel(val category: String, val title: String, val description: String, val fallback: Boolean)

sealed interface ShopLabelResult {
    data class Found(val label: ShopLabel) : ShopLabelResult

    /** The ID or category is not in this app's bundle: never shown, never replaced by another description. */
    data object Unknown : ShopLabelResult
}
