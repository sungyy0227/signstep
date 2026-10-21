package com.koreansignswipe.ui.navigation

import com.koreansignswipe.domain.model.SessionId

/** Top-level screens. Only ids and simple flags travel with a route; learning data stays in the store. */
sealed interface Route {
    /** Before the saved learning and preferences have been read once. */
    data object Loading : Route

    /** SC-01. [replay] is "How swiping works" from Settings: Done returns there and saves nothing. */
    data class Onboarding(val replay: Boolean) : Route

    /** SC-02. */
    data object Home : Route

    /** SC-04 for the saved session. */
    data class Learning(val sessionId: SessionId) : Route

    /** SC-08 entry. */
    data object Settings : Route
}
