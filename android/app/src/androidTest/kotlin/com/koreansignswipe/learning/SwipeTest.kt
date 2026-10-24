package com.koreansignswipe.learning

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.containsAnywhere
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** PRD 6.2/6.3 with real touch events on the photo card of the real APK graph (empty Room database). */
@HiltAndroidTest
class SwipeTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private val g01 = CardId("g01")
    private fun saved(): LearningState = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning.state }
    private fun card() = compose.onNodeWithTag("deck-front")
    private fun peekShown() = compose.onAllNodes(hasTestTag("peek"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun startFood() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("deck-front")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Drags from the card centre by [fraction] of the card width, optionally releasing. */
    private fun drag(fraction: Float, release: Boolean = true) = card().performTouchInput {
        down(center)
        moveBy(Offset(width * fraction / 2, 0f))
        moveBy(Offset(width * fraction / 2, 0f))
        if (release) up()
    }

    @Test fun swipeRightSavesKnownLikeTheButton() { // QUIZ-10, AC-03
        startFood()
        drag(0.35f)
        compose.waitForText("2 / 10")
        val swiped = saved()
        val bySwipe = swiped.records.getValue(g01)
        assertEquals(LearningStatus.KNOWN, bySwipe.status)
        assertEquals(3, bySwipe.level)
        assertEquals(604_800_000L, bySwipe.nextReviewAtMs - bySwipe.lastStudiedAtMs)
        assertNull(swiped.pendingAnswer)
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("3 / 10")
        val byButton = saved().records.getValue(CardId("g02"))
        assertEquals("button and swipe save the same thing", bySwipe.status, byButton.status)
        assertEquals(bySwipe.level, byButton.level)
        assertEquals(bySwipe.nextReviewAtMs - bySwipe.lastStudiedAtMs, byButton.nextReviewAtMs - byButton.lastStudiedAtMs)
        assertEquals(2, saved().session?.cursor)
    }

    @Test fun swipeLeftOpensTheAnswer() {
        startFood()
        drag(-0.35f, release = false)
        assertFalse("a left drag never previews the meaning", peekShown())
        card().performTouchInput { up() }
        compose.waitForText("Coffee")
        compose.onNodeWithText("Got it, next sign").assertExists()
        assertEquals(g01, saved().pendingAnswer)
        assertEquals(LearningStatus.REVIEW, saved().records.getValue(g01).status)
    }

    @Test fun shortOrVerticalDragDoesNothing() { // GST-01, GST-03
        startFood()
        drag(0.2f)
        card().performTouchInput { down(center); moveBy(Offset(0f, 80f)); moveBy(Offset(width * 0.6f, 0f)); up() }
        compose.waitForIdle()
        compose.onNodeWithText("1 / 10").assertExists()
        assertTrue(saved().records.isEmpty())
    }

    @Test fun frameExitCommitsOnce() { // GST-04, GST-05
        startFood()
        card().performTouchInput { down(center); moveBy(Offset(width * 0.3f, 0f)); moveBy(Offset(width * 1.2f, 0f)) }
        compose.waitUntil(5_000) { saved().records.isNotEmpty() }
        assertEquals("completed at the edge, before the finger lifts", LearningStatus.KNOWN, saved().records.getValue(g01).status)
        card().performTouchInput { moveBy(Offset(-width * 2f, 0f)); up() }
        compose.waitForText("2 / 10")
        assertEquals("nothing more after the edge", 1, saved().records.size)
        assertEquals(1, saved().session?.cursor)
    }

    @Test fun secondPointerCannotFinishFirst() { // GST-06
        startFood()
        card().performTouchInput {
            down(0, center)
            down(1, center + Offset(0f, 40f))
            moveBy(1, Offset(width * 0.6f, 0f))
            up(1)
            moveBy(0, Offset(width * 0.1f, 0f))
            up(0)
        }
        compose.waitForIdle()
        assertTrue("the second finger never classifies", saved().records.isEmpty())
        drag(0.35f)
        compose.waitForText("2 / 10")
        assertEquals(1, saved().records.size)
    }

    @Test fun cancelLeavesNoRecord() { // GST-07
        startFood()
        card().performTouchInput { down(center); moveBy(Offset(width * 0.4f, 0f)); cancel() }
        compose.waitForIdle()
        assertFalse(peekShown())
        assertTrue(saved().records.isEmpty())
        compose.onNodeWithText("1 / 10").assertExists()
    }

    @Test fun holdRightPeeksThenReleaseSavesKnown() { // AC-25
        startFood()
        drag(0.35f, release = false)
        compose.waitUntil(5_000) { peekShown() }
        assertTrue("held: nothing saved yet", saved().records.isEmpty())
        assertFalse("the preview is not in the accessibility tree",
            compose.onAllNodes(containsAnywhere("Coffee")).fetchSemanticsNodes().isNotEmpty())
        card().performTouchInput { up() }
        compose.waitForText("2 / 10")
        assertFalse(peekShown())
        assertEquals(LearningStatus.KNOWN, saved().records.getValue(g01).status)
    }

    @Test fun dragBackFromPeekSavesNothing() { // AC-25
        startFood()
        drag(0.35f, release = false)
        compose.waitUntil(5_000) { peekShown() }
        card().performTouchInput { moveBy(Offset(-width * 0.3f, 0f)); up() }
        compose.waitForIdle()
        assertFalse(peekShown())
        assertTrue(saved().records.isEmpty())
        compose.onNodeWithText("1 / 10").assertExists()
    }

    @Test fun farLeftFromPeekSavesReview() { // AC-25
        startFood()
        drag(0.35f, release = false)
        compose.waitUntil(5_000) { peekShown() }
        card().performTouchInput { moveBy(Offset(-width * 0.35f, 0f)); moveBy(Offset(-width * 0.35f, 0f)); up() }
        compose.waitForText("Got it, next sign")
        assertEquals(LearningStatus.REVIEW, saved().records.getValue(g01).status)
        assertEquals(g01, saved().pendingAnswer)
    }
}
