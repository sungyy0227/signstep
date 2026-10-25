package com.koreansignswipe.flow

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionMode
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.port.LearningStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** SEL-10 and the two review scopes on the real APK and Room: home Review, summary Review again and All signs sets. */
@HiltAndroidTest
class ReviewScopeTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun state(): LearningState = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning.state }
    private fun knowIt() = compose.onNodeWithContentDescription("I know it").performClick()
    private fun dontKnow() = compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()

    /** Culture & stays: g15 Review, g18 Known, g20 Review, then the summary. */
    private fun finishPlacesWithTwoReviews() {
        compose.startVisibleCategory("Culture & stays")
        compose.waitForText("1 / 3")
        dontKnow()
        compose.waitForText("Got it, next sign")
        compose.onNodeWithText("Got it, next sign").performClick()
        compose.waitForText("2 / 3")
        knowIt()
        compose.waitForText("3 / 3")
        dontKnow()
        compose.waitForText("See my results")
        compose.onNodeWithText("See my results").performClick()
        compose.waitForTextContaining("Session complete")
    }

    @Test fun homeReviewDiffersFromSessionReview() {
        compose.passOnboarding()
        // An earlier session leaves g11 to review.
        compose.startVisibleCategory("Shops & daily life")
        compose.waitForText("1 / 7")
        dontKnow()
        compose.waitForText("Got it, next sign")
        compose.onNodeWithText("Got it, next sign").performClick()
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()
        compose.startFirstSetOf("Culture & stays") // the Shops session is still active
        compose.waitForText("Start new session")
        compose.onNodeWithText("Start new session").performClick()
        compose.waitForText("1 / 3")
        dontKnow()
        compose.waitForText("Got it, next sign")
        compose.onNodeWithText("Got it, next sign").performClick()
        compose.waitForText("2 / 3")
        knowIt()
        compose.waitForText("3 / 3")
        dontKnow()
        compose.waitForText("See my results")
        compose.onNodeWithText("See my results").performClick()
        compose.waitForTextContaining("Session complete")

        compose.onNodeWithContentDescription("Review these 2 signs again").performScrollTo().performClick()
        compose.waitForText("1 / 2")
        val sessionReview = state().session!!
        assertTrue(sessionReview.origin is SessionRequest.Review && (sessionReview.origin as SessionRequest.Review).scope is ReviewScope.Session)
        assertEquals("only this session's cards", listOf("g15", "g20"), sessionReview.cardIds.map { it.value }.sorted())

        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()
        compose.onNodeWithContentDescription("Review 3 signs").performScrollTo().performClick()
        compose.waitForText("Start new session")
        compose.onNodeWithText("Start new session").performClick()
        compose.waitForText("1 / 3")
        val all = state().session!!
        assertEquals(SessionRequest.Review(ReviewScope.All), all.origin)
        assertEquals("home Review also takes the older g11", listOf("g11", "g15", "g20"), all.cardIds.map { it.value }.sorted())
    }

    @Test fun allSignsStartsAKnownSetAgain() { // SEL-10
        compose.passOnboarding()
        finishPlacesWithTwoReviews()
        compose.onNodeWithContentDescription("Back to home").performScrollTo().performClick()
        compose.waitForHome()
        compose.onNodeWithContentDescription("All signs").performScrollTo().performClick()
        compose.waitForText("Set 1")
        compose.onNodeWithText("Culture & stays").performClick()
        compose.waitForText("Set 1")
        compose.onNodeWithText("3 signs · known ones included").performScrollTo()
        assertTrue("the list has no meanings", compose.onAllNodesWithText("Hanbok rental", substring = true).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Start this set").performScrollTo().performClick()
        compose.waitForText("1 / 3")
        val browse = state().session!!
        assertEquals(SessionMode.BROWSE, browse.mode)
        assertEquals("the known g18 is studied again", listOf(CardId("g15"), CardId("g18"), CardId("g20")), browse.cardIds)
    }
}
