package com.koreansignswipe.navigation

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.BackPolicy
import com.koreansignswipe.ui.navigation.Overlay
import com.koreansignswipe.ui.navigation.Route
import org.junit.Assert.assertEquals
import org.junit.Test

/** SRS 8.2 as a table (UI-02/03). */
class BackPolicyTest {
    private val learning = Route.Learning(SessionId("s1"))
    private fun back(route: Route, overlay: Overlay = Overlay.NONE, pending: Boolean = false, saving: Boolean = false, summary: Boolean = false) =
        BackPolicy.resolve(AppNavigationState(route, overlay, pending, saving, summary))

    @Test fun pendingBackDoesNotAcknowledge() { // UI-03
        assertEquals(BackDecision.KeepAnswer, back(learning, pending = true))
        assertEquals("not even while its save is running", BackDecision.WaitForSave, back(learning, pending = true, saving = true))
    }

    @Test fun photoClosesFirst() {
        assertEquals(BackDecision.ClosePhoto, back(learning, Overlay.PHOTO))
        assertEquals(BackDecision.ClosePhoto, back(Route.Detail(CardId("g01")), Overlay.PHOTO))
    }

    @Test fun savingWaitsAndDialogsCancel() {
        assertEquals(BackDecision.WaitForSave, back(learning, saving = true))
        assertEquals(BackDecision.WaitForSave, back(Route.Settings, Overlay.DIALOG, saving = true))
        assertEquals(BackDecision.DismissDialog, back(Route.Settings, Overlay.DIALOG))
        assertEquals(BackDecision.DismissDialog, back(Route.Home, Overlay.DIALOG))
    }

    @Test fun eachScreenGoesWhereThePrdSays() { // UI-02
        assertEquals(BackDecision.LeaveLearning, back(learning))
        assertEquals(BackDecision.LeaveSummary, back(learning, summary = true))
        assertEquals(BackDecision.Records, back(Route.Detail(CardId("g01"))))
        assertEquals(BackDecision.Home, back(Route.Settings))
        assertEquals(BackDecision.Home, back(Route.Browse()))
        assertEquals(BackDecision.Home, back(Route.Records))
        assertEquals(BackDecision.Home, back(Route.Streak))
        assertEquals(BackDecision.LeaveQuiz, back(Route.Quiz))
        assertEquals(BackDecision.Settings, back(Route.Onboarding(replay = true)))
    }

    @Test fun firstGuideAndHomeUseTheSystemDefault() {
        assertEquals("the guide is not marked done", BackDecision.Exit, back(Route.Onboarding(replay = false)))
        assertEquals(BackDecision.Exit, back(Route.Home))
        assertEquals(BackDecision.Exit, back(Route.Loading))
    }
}
