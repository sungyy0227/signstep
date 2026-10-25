package com.koreansignswipe.learning

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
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

/** FR-26 / AC-26 on the real APK and Room: I know it button → check → I didn't know → answer → next, and Undo after it. */
@HiltAndroidTest
class KnownCorrectionTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun saved(): VersionedLearning = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
    private fun knowIt() = compose.onNodeWithContentDescription("I know it").performClick()
    private fun checkShown() = compose.onAllNodes(hasTestTag("known-check"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun startFood() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
    }

    @Test fun buttonKnownShowsCheckForFourSeconds() {
        startFood()
        knowIt()
        compose.waitForText("I didn’t know")
        assertTrue(checkShown())
        compose.onNodeWithText("Coffee", substring = true).assertExists()
        compose.waitUntil(6_000) { !checkShown() }
        assertEquals(LearningStatus.KNOWN, saved().state.records[CardId("g01")]?.status)
    }

    @Test fun didntKnowOpensTheAnswerThenNext() {
        startFood()
        knowIt()
        compose.waitForText("I didn’t know")
        val before = saved()
        compose.onNodeWithText("I didn’t know").performClick()
        compose.waitForText("Got it, next sign")
        val corrected = saved()
        assertEquals("one commit", before.revision + 1, corrected.revision)
        val record = corrected.state.records.getValue(CardId("g01"))
        assertEquals(LearningStatus.REVIEW, record.status)
        assertEquals(0 to 1, record.correctCount to record.wrongCount)
        assertEquals(CardId("g01"), corrected.state.pendingAnswer)
        assertEquals("the session result stays one choice", 1, corrected.state.session?.results?.size)
        compose.onNodeWithText("Got it, next sign").performClick()
        compose.waitForText("2 / 10")
        assertNull(saved().state.pendingAnswer)
    }

    @Test fun undoAfterCorrectionRestoresBeforeKnown() {
        startFood()
        knowIt()
        compose.waitForText("I didn’t know")
        compose.onNodeWithText("I didn’t know").performClick()
        compose.waitForText("Undo this swipe")
        compose.onNodeWithText("Undo this swipe").performClick()
        compose.waitForText("1 / 10")
        val state = saved().state
        assertTrue(state.records.isEmpty())
        assertTrue(state.history.isEmpty())
        assertEquals(0, state.session?.cursor)
    }

    @Test fun lastCardButtonKnownSkipsCheck() {
        compose.passOnboarding()
        compose.startVisibleCategory("Culture & stays")
        compose.waitForText("1 / 3")
        knowIt()
        compose.waitForText("2 / 3")
        knowIt()
        compose.waitForText("3 / 3")
        knowIt()
        compose.waitForTextContaining("Session complete")
        assertTrue("the last photo goes straight to the summary", !checkShown())
    }
}
