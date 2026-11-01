package com.koreansignswipe.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/** What sits over the route when Back is pressed. */
enum class Overlay { NONE, PHOTO, DIALOG }

/** The part of the screen state that decides Back (SRS 8.2). */
data class AppNavigationState(
    val route: Route,
    val overlay: Overlay = Overlay.NONE,
    /** DG-01 is open: an answer is waiting for Got it / See my results. */
    val answerPending: Boolean = false,
    /** A command or write is in flight. */
    val saving: Boolean = false,
    /** SC-05 is shown for the finished session. */
    val summary: Boolean = false,
)

sealed interface BackDecision {
    data object ClosePhoto : BackDecision
    data object DismissDialog : BackDecision
    /** Back never confirms the answer; the popup stays (UI-03). */
    data object KeepAnswer : BackDecision
    /** Nothing moves until the store answers. */
    data object WaitForSave : BackDecision
    /** SC-04 → home; the active session stays for Continue. */
    data object LeaveLearning : BackDecision
    /** SC-05 → home; leaving the result ends the Undo window. */
    data object LeaveSummary : BackDecision
    /** The quiz decides: Leave this quiz? when answers exist, else home. */
    data object LeaveQuiz : BackDecision
    data object Home : BackDecision
    data object Records : BackDecision
    data object Settings : BackDecision
    /** The OS default (close or background the app); nothing is saved or cleared. */
    data object Exit : BackDecision
}

/** Back for [state]: the system default when the policy says [BackDecision.Exit], otherwise [onDecision]. */
@Composable
fun PolicyBackHandler(state: AppNavigationState, onDecision: (BackDecision) -> Unit) {
    val decision = BackPolicy.resolve(state)
    BackHandler(enabled = decision != BackDecision.Exit) { onDecision(decision) }
}

/**
 * Android Back for every screen, in priority order: the photo viewer closes, a running save is waited for,
 * a dialog is cancelled, a pending answer stays, then each route goes where SRS 8.2 says. The web's Esc
 * (confirm the answer) is deliberately not carried over.
 */
object BackPolicy {
    fun resolve(state: AppNavigationState): BackDecision = when {
        state.overlay == Overlay.PHOTO -> BackDecision.ClosePhoto
        state.saving -> BackDecision.WaitForSave
        state.overlay == Overlay.DIALOG -> BackDecision.DismissDialog
        state.answerPending -> BackDecision.KeepAnswer
        else -> when (val route = state.route) {
            is Route.Learning -> if (state.summary) BackDecision.LeaveSummary else BackDecision.LeaveLearning
            is Route.Detail, is Route.SignDetail -> BackDecision.Records
            is Route.Onboarding -> if (route.replay) BackDecision.Settings else BackDecision.Exit
            Route.Quiz -> BackDecision.LeaveQuiz
            is Route.Browse, Route.Records, Route.Settings, Route.Streak, Route.Missions, Route.Interpret -> BackDecision.Home
            Route.Home, Route.Loading -> BackDecision.Exit
        }
    }
}
