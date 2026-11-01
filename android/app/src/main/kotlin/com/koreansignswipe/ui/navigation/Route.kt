package com.koreansignswipe.ui.navigation

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.SessionId

/** Top-level screens. Only ids and simple flags travel with a route; learning data stays in the store. */
sealed interface Route {
    /** Before the saved learning and preferences have been read once. */
    data object Loading : Route

    /** SC-01. [replay] is "How swiping works" from Settings: Done returns there and saves nothing. */
    data class Onboarding(val replay: Boolean) : Route

    /** SC-02. */
    data object Home : Route

    /** SC-03 All signs, opened on [categoryId] (the first category when null). */
    data class Browse(val categoryId: CategoryId? = null) : Route

    /** SC-11..13 four-choice quiz (start, questions, result live in its ViewModel). */
    data object Quiz : Route
    data object Missions : Route

    /** SC-18 sign meaning interpreter: what does this Korean sign mean? */
    data object Interpret : Route

    /** SC-10 Study streak. */
    data object Streak : Route

    /** SC-06 My words. */
    data object Records : Route

    /** SC-07 for one studied card; Back returns to [Records] with its filter and scroll. */
    data class Detail(val cardId: CardId) : Route

    /** FR-56 one saved sign; Back returns to [Records] on its Saved Signs section. */
    data class SignDetail(val requestId: String) : Route

    /** SC-04 for the saved session. */
    data class Learning(val sessionId: SessionId) : Route

    /** SC-08 entry. */
    data object Settings : Route
}
