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

    /** Travel & facilities: g18 and g37 Review, the other eight Known, then the summary. */
    private fun finishPlacesWithTwoReviews() {
        compose.startVisibleCategory("Travel & facilities")
        for (index in 1..10) {
            compose.waitForText("$index / 10")
            if (index == 1 || index == 10) {
                dontKnow()
                val next = if (index == 10) "See my results" else "Got it, next sign"
                compose.waitForText(next)
                compose.onNodeWithText(next).performClick()
            } else {
                knowIt()
            }
        }
        compose.waitForTextContaining("Session complete")
    }

    @Test fun homeReviewDiffersFromSessionReview() {
        compose.passOnboarding()
        // An earlier session leaves g11 to review.
        compose.startVisibleCategory("Shops & daily life")
        compose.waitForText("1 / 10")
        dontKnow()
        compose.waitForText("Got it, next sign")
        compose.onNodeWithText("Got it, next sign").performClick()
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()
        compose.startFirstSetOf("Travel & facilities") // the Shops session is still active
        compose.waitForText("Start new session")
        compose.onNodeWithText("Start new session").performClick()
        for (index in 1..10) {
            compose.waitForText("$index / 10")
            if (index == 1 || index == 10) {
                dontKnow()
                val next = if (index == 10) "See my results" else "Got it, next sign"
                compose.waitForText(next)
                compose.onNodeWithText(next).performClick()
            } else {
                knowIt()
            }
        }
        compose.waitForTextContaining("Session complete")

        compose.onNodeWithText("Review 2 again").performClick() // the summary footer is fixed
        compose.waitForText("1 / 2")
        val sessionReview = state().session!!
        assertTrue(sessionReview.origin is SessionRequest.Review && (sessionReview.origin as SessionRequest.Review).scope is ReviewScope.Session)
        assertEquals("only this session's cards", listOf("g18", "g37"), sessionReview.cardIds.map { it.value }.sorted())

        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()
        compose.onNodeWithContentDescription("Review 3 signs").performScrollTo().performClick()
        compose.waitForText("Start new session")
        compose.onNodeWithText("Start new session").performClick()
        compose.waitForText("1 / 3")
        val all = state().session!!
        assertEquals(SessionRequest.Review(ReviewScope.All), all.origin)
        assertEquals("home Review also takes the older g11", listOf("g11", "g18", "g37"), all.cardIds.map { it.value }.sorted())
    }

    @Test fun allSignsStartsAKnownSetAgain() { // SEL-10
        compose.passOnboarding()
        finishPlacesWithTwoReviews()
        compose.onNodeWithText("Back to home").performClick()
        compose.waitForHome()
        compose.onNodeWithContentDescription("All signs").performScrollTo().performClick()
        compose.waitForText("Set 1")
        compose.onNodeWithText("Travel & facilities").performClick()
        compose.waitForText("Set 1")
        compose.onNodeWithText("10 signs · known ones included").performScrollTo()
        assertTrue("the list has no meanings", compose.onAllNodesWithText("Guesthouse", substring = true).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Start this set").performScrollTo().performClick()
        compose.waitForText("1 / 10")
        val browse = state().session!!
        assertEquals(SessionMode.BROWSE, browse.mode)
        assertEquals("the known g29 and all ten signs are studied again", listOf("g18", "g29", "g30", "g31", "g32", "g33", "g34", "g35", "g36", "g37").map(::CardId), browse.cardIds)
    }
}
