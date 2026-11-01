package com.koreansignswipe.learning

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.containsAnywhere
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** QUIZ-01..07 through the real APK graph and an empty real Room database, using the buttons only. */
@HiltAndroidTest
class RecallFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun saved(): VersionedLearning = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
    private fun dontKnow() = compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()
    private fun knowIt() = compose.onNodeWithContentDescription("I know it").performClick()
    private fun visible(fragment: String) =
        compose.onAllNodes(containsAnywhere(fragment), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun previews() = compose.onAllNodes(hasTestTag("deck-preview"), useUnmergedTree = true).fetchSemanticsNodes().size

    private fun startFood() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
    }

    @Test fun leftRevealsOnlyAfterSave() { // QUIZ-01, QUIZ-03
        startFood()
        assertTrue("no meaning, context or answer title before the choice",
            !visible("Coffee") && !visible("On a sign, this usually means a café serves coffee") && !visible("커피") && !visible("Learning · review tomorrow"))
        dontKnow()
        compose.waitForText("Coffee")
        compose.onNodeWithText("커피").assertIsDisplayed()
        compose.onNodeWithText("Got it, next sign").assertIsDisplayed()
        val state = saved().state
        assertEquals(CardId("g01"), state.pendingAnswer)
        assertEquals(LearningStatus.REVIEW, state.records[CardId("g01")]?.status)
        assertEquals(1, state.session?.cursor)
    }

    /**
     * QUIZ-02 as narrowed by FR-26: a KNOWN choice never opens the answer and the next question carries
     * no meaning. The four-second check of the card just answered with the button is the allowed exception.
     */
    @Test fun rightNeverRevealsMeaning() { // QUIZ-02
        startFood()
        knowIt()
        compose.waitForText("2 / 10")
        assertTrue("no answer sheet and nothing of the next card",
            !visible("Learning · review tomorrow") && !visible("Got it, next sign") && !visible("Bakery") && !visible("빵집"))
        val state = saved().state
        assertEquals(LearningStatus.KNOWN, state.records[CardId("g01")]?.status)
        assertNull(state.pendingAnswer)
    }

    @Test fun lastLeftWaitsBeforeSummary() { // QUIZ-06
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        repeat(9) { index ->
            compose.waitForText("${index + 1} / 10")
            knowIt()
        }
        compose.waitForText("10 / 10")
        dontKnow()
        compose.waitForText("See my results")
        val pending = saved().state
        assertEquals(SessionLifecycle.COMPLETED, pending.session?.lifecycle)
        assertEquals(CardId("g37"), pending.pendingAnswer)
        assertTrue("the answer comes before the summary", !visible("Session complete"))
        compose.onNodeWithText("See my results").performClick()
        compose.waitForTextContaining("Session complete")
        compose.waitForTextContaining("· 10 signs")
        compose.onNodeWithText("버스정류장").assertIsDisplayed()
        compose.onNodeWithText("Bus stop").assertIsDisplayed()
        assertNull(saved().state.pendingAnswer)
    }

    @Test fun deckUsesNextRealCards() { // QUIZ-07: back cards 2 → 1 → 0
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        assertEquals(2, previews())
        repeat(7) { index ->
            compose.waitForText("${index + 1} / 10")
            knowIt()
        }
        compose.waitForText("8 / 10")
        assertEquals(2, previews())
        knowIt()
        compose.waitForText("9 / 10")
        assertEquals(1, previews())
        knowIt()
        compose.waitForText("10 / 10")
        assertEquals("no fake back card behind the last photo", 0, previews())
    }

    @Test fun buttonsCompleteATenSignSession() {
        startFood()
        for (index in 1..10) {
            compose.waitForText("$index / 10")
            if (index % 2 == 1) {
                dontKnow()
                val next = if (index == 10) "See my results" else "Got it, next sign"
                compose.waitForText(next)
                compose.onNodeWithText(next).performClick()
            } else {
                knowIt()
            }
        }
        compose.waitForTextContaining("Session complete")
        compose.waitForTextContaining("today’s goal met · 10 signs")
        val state = saved().state
        assertEquals(10, state.records.size)
        assertEquals(5, state.records.values.count { it.status == LearningStatus.REVIEW })
        assertEquals(SessionLifecycle.COMPLETED, state.session?.lifecycle)
        assertNull(state.pendingAnswer)
        compose.onNodeWithText("Back to home").performClick()
        compose.waitForHome()
        compose.waitForText("Review 5")
    }
}
