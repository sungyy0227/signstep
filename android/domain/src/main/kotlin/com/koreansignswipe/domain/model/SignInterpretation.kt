package com.koreansignswipe.domain.model

/** FR-52/53: what the interpreter could do with the photo's main Korean sign. */
enum class SignReadStatus {
    READ,
    UNREADABLE,
    NO_KOREAN,
}

/** One key word or expression from the sign; [isName] marks a brand or proper noun that is not translated. */
data class SignTerm(val korean: String, val explanation: String, val isName: Boolean)

/**
 * The interpreter's answer, written once in [language] (the app language when it was asked, FR-57) and shown as
 * it is from then on. A READ result has the sign's Korean text, its meaning and 1–6 terms; the others are empty.
 */
data class SignInterpretation(
    val requestId: String,
    val status: SignReadStatus,
    val koreanText: String,
    val meaning: String,
    val terms: List<SignTerm>,
    val context: String,
    val language: String,
    val interpretVersion: String,
    val modelVersion: String,
)

/** FR-54: one interpreted sign kept on this device, with when it was saved. */
data class SavedSign(val interpretation: SignInterpretation, val savedAtMs: Long)

/** Errors reuse the field mission's codes: the same server, access token and network rules apply. */
sealed interface InterpretResult {
    data class Success(val interpretation: SignInterpretation) : InterpretResult

    data class Error(
        val code: MissionError,
        val retryable: Boolean = false,
        val retryAfterSeconds: Int = 0,
        val balance: CreditBalance? = null,
    ) : InterpretResult
}

/** The server contract the app speaks and the languages it can ask for. */
object SignInterpreterContract {
    const val VERSION = "sign-meaning-v1"
    val LANGUAGES = listOf("en", "ja", "zh-CN", "zh-TW")

    /** The pack tag of the app language, or English when the interpreter cannot answer in it. */
    fun languageFor(locale: LearnerLocale): String = locale.language.takeIf { it in LANGUAGES } ?: "en"
}
