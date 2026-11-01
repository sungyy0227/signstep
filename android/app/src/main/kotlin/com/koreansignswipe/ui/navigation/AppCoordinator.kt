package com.koreansignswipe.ui.navigation

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.policy.ResumePolicy
import com.koreansignswipe.domain.policy.ResumeTarget
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.ui.components.AppTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * Process-wide navigation state. The first route comes from the saved data through ResumePolicy:
 * read failure → restricted home, unconfirmed answer → its session, then onboarding or home.
 * Only ids travel with a route; the session itself is always read from the store.
 */
class AppCoordinator(
    private val learning: LearningStore,
    private val preferences: PreferencesStore,
) {
    private val current = MutableStateFlow<Route>(Route.Loading)
    private val failure = MutableStateFlow<StoreFailure?>(null)

    val route: StateFlow<Route> = current.asStateFlow()

    /** Set while saved learning could not be read; home blocks new learning until a retry succeeds. */
    val readFailure: StateFlow<StoreFailure?> = failure.asStateFlow()

    /** Reads saved learning and preferences and picks the route. Also the read-error "Try again". */
    suspend fun resolve() {
        // Unreadable preferences only repeat the guide; they never block learning.
        val onboarded = (preferences.observe().first() as? PreferencesResult.Loaded)?.preferences?.onboardingComplete == true
        when (val target = ResumePolicy.resolve(learning.read(), onboarded)) {
            is ResumeTarget.ReadFailure -> {
                failure.value = target.reason
                current.value = Route.Home
            }
            is ResumeTarget.AnswerPending -> settle(Route.Learning(target.sessionId))
            ResumeTarget.Onboarding -> settle(Route.Onboarding(replay = false))
            ResumeTarget.Home -> settle(Route.Home)
        }
    }

    fun completeOnboarding() = settle(Route.Home)
    fun openLearning(sessionId: SessionId) { current.value = Route.Learning(sessionId) }
    fun goHome() { current.value = Route.Home }
    fun openSettings() { current.value = Route.Settings }
    fun openBrowse(categoryId: CategoryId?) { current.value = Route.Browse(categoryId) }
    fun openRecords() { current.value = Route.Records }
    fun openStreak() { current.value = Route.Streak }
    fun openMissions() { current.value = Route.Missions }
    fun openInterpret() { current.value = Route.Interpret }
    fun openQuiz() { current.value = Route.Quiz }
    fun openDetail(cardId: CardId) { current.value = Route.Detail(cardId) }
    fun backFromDetail() { current.value = Route.Records }
    fun openSign(requestId: String) { current.value = Route.SignDetail(requestId) }

    /** The bottom tabs of Home, My words and Settings. */
    fun openTab(tab: AppTab) = when (tab) {
        AppTab.LEARN -> goHome()
        AppTab.RECORDS -> openRecords()
        AppTab.SETTINGS -> openSettings()
    }
    fun replayOnboarding() { current.value = Route.Onboarding(replay = true) }
    fun finishReplay() { current.value = Route.Settings }

    private fun settle(route: Route) {
        failure.value = null
        current.value = route
    }
}
