package com.koreansignswipe.platform.locale

import com.koreansignswipe.domain.model.LearnerLocale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Whether a choice changed the app language (the platform then recreates the screen) or was already in force. */
sealed interface LanguageApplyResult {
    data class Applied(val state: AppLanguageState) : LanguageApplyResult
    data class Unchanged(val state: AppLanguageState) : LanguageApplyResult
}

/**
 * The app language, kept by the platform (per-app language) and never in the learning database. [state]
 * also follows a change made in the system settings once the screen reads it again ([refresh]).
 */
interface AppLanguagePort {
    val state: StateFlow<AppLanguageState>

    fun current(): AppLanguageState = state.value

    /** Main thread only: the platform applies the language and recreates the activity. */
    fun choose(choice: LanguageChoice): LanguageApplyResult

    /** Reads the platform again, e.g. after the language was changed outside the app. */
    fun refresh()
}

/** The language of bundled content (meanings, places, quiz clues): now, and again after every change. */
fun AppLanguagePort.learnerLocales(): Flow<LearnerLocale> = state.map { LearnerLocale(it.shown) }.distinctUntilChanged()
