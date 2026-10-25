package com.koreansignswipe.platform.locale

/** Settings › Language: follow the device, or a fixed app language (SRS FR-24, design 8.2). */
sealed interface LanguageChoice {
    data object System : LanguageChoice
    data class Explicit(val language: String) : LanguageChoice
}

/** What the learner chose and the supported language the app shows because of it. */
data class AppLanguageState(val choice: LanguageChoice, val shown: String)

/**
 * Pure language rules. The platform's app language list is the single source of the choice; nothing is
 * stored in the learning database. Tags are reduced to their language (en-GB → en).
 */
object LanguageSelectionPolicy {
    const val FALLBACK = "en"
    val SUPPORTED = listOf("en", "ja")

    /** An app choice wins over the device list; otherwise the device's first supported language, else English. */
    fun resolve(appLocales: List<String>, deviceLocales: List<String>): String =
        (appLocales + deviceLocales).firstNotNullOfOrNull { supported(it) } ?: FALLBACK

    /** The platform's app language list for a choice; System default is the empty list. */
    fun appLocalesFor(choice: LanguageChoice): List<String> = when (choice) {
        LanguageChoice.System -> emptyList()
        is LanguageChoice.Explicit -> listOf(choice.language)
    }

    /** Reads the choice back from the platform list; a tag the app does not offer counts as no choice. */
    fun choiceOf(appLocales: List<String>): LanguageChoice =
        appLocales.firstOrNull()?.let(::supported)?.let { LanguageChoice.Explicit(it) } ?: LanguageChoice.System

    private fun supported(tag: String): String? = language(tag).takeIf { it in SUPPORTED }

    private fun language(tag: String) = tag.substringBefore('-').substringBefore('_').lowercase()
}
