package com.koreansignswipe.learning

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForText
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

/** UND-01..05 through the real APK graph and Room: the top bar, the answer and the summary undo the same way. */
@HiltAndroidTest
class UndoFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun saved(): VersionedLearning = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
    private fun state(): LearningState = saved().state
    private fun knowIt() = compose.onNodeWithContentDescription("I know it").performClick()
    private fun dontKnow() = compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()
    private fun waitUntilSaved(check: (LearningState) -> Boolean) = compose.waitUntil(10_000) { check(state()) }

    private fun startPlaces() {
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
    }

    @Test fun undoRestoresPreviousDates() { // UND-01, UND-02
        startPlaces()
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        val before = saved()
        knowIt()
        compose.waitForText("2 / 10")
        val known: LearningRecord? = state().records[CardId("g18")]
        assertEquals(LearningStatus.KNOWN, known?.status)
        compose.onNodeWithText("Undo").performClick()
        compose.waitForText("1 / 10")
        val after = saved()
        assertNull("the record made by the undone choice is gone", after.state.records[CardId("g18")])
        assertEquals(before.state, after.state)
        assertTrue("an Undo is a new commit", after.revision > before.revision + 1)
    }

    @Test fun undoFromPendingAndSummary() { // UND-03, UND-04
        startPlaces()
        dontKnow()
        compose.waitForText("Undo this swipe")
        compose.onNodeWithText("Undo this swipe").performClick()
        compose.waitForText("1 / 10")
        assertNull(state().pendingAnswer)
        assertTrue(state().records.isEmpty())

        repeat(10) { index ->
            compose.waitForText("${index + 1} / 10")
            knowIt()
        }
        compose.waitForText("Undo last swipe")
        assertEquals(SessionLifecycle.COMPLETED, state().session?.lifecycle)
        compose.onNodeWithText("Undo last swipe").performClick() // the summary footer is fixed
        compose.waitForText("10 / 10")
        assertEquals(SessionLifecycle.ACTIVE, state().session?.lifecycle)
        assertEquals(9, state().records.size)
    }

    @Test fun secondUndoRejected() { // UND-05
        startPlaces()
        knowIt()
        compose.waitForText("2 / 10")
        knowIt()
        compose.waitForText("3 / 10")
        compose.onNodeWithText("Undo").performClick()
        compose.waitForText("2 / 10")
        waitUntilSaved { it.session?.cursor == 1 }
        val revision = saved().revision
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals("one Undo per choice", revision, saved().revision)
        assertEquals(1, state().records.size)
    }
}
