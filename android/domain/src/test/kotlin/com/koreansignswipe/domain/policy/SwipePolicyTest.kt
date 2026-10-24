package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.GestureConfig
import com.koreansignswipe.domain.model.GestureFrame
import com.koreansignswipe.domain.model.GestureOutcome
import com.koreansignswipe.domain.model.GestureSample
import com.koreansignswipe.domain.model.GestureState
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.PeekChange
import com.koreansignswipe.domain.model.SwipeVisual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PRD 6.2/6.3 with the prototype's geometry: a 320-unit card inside a 100..490 × 100..744 app frame. */
class SwipePolicyTest {
    private class Gesture(density: Float = 1f) {
        private val d = density
        private val config = GestureConfig.forDensity(density)
        private val frame = GestureFrame(100f * d, 100f * d, 490f * d, 744f * d)
        var state: GestureState = GestureState.Idle
        val outcomes = mutableListOf<GestureOutcome>()
        val peeks = mutableListOf<PeekChange>()
        var visual = SwipeVisual.REST

        private fun apply(sample: GestureSample) {
            val decision = SwipePolicy.reduce(state, sample, config)
            state = decision.state
            outcomes += decision.outcome
            if (decision.peek != PeekChange.NONE) peeks += decision.peek
            visual = decision.visual
        }

        fun down(x: Float, y: Float = 300f, id: Long = 1, primary: Boolean = true) =
            apply(GestureSample.Down(id, x * d, y * d, 320f * d, frame, primary))
        fun move(x: Float, y: Float = 300f, id: Long = 1) = apply(GestureSample.Move(id, x * d, y * d))
        fun up(x: Float, y: Float = 300f, id: Long = 1) = apply(GestureSample.Up(id, x * d, y * d))
        fun cancel(id: Long = 1) = apply(GestureSample.Cancel(id))

        val commits get() = outcomes.filterIsInstance<GestureOutcome.Commit>().map { it.status }
        val last get() = outcomes.last()
    }

    private fun swipe(from: Float, by: Float, density: Float = 1f) = Gesture(density).apply {
        down(from); move(from + by); up(from + by)
    }

    @Test fun quarterWidthCommits() { // GST-01: 79.68 / 80 / 80.32 of a 320 card
        assertEquals(emptyList<Any>(), swipe(200f, 79.68f).commits)
        assertEquals(GestureOutcome.Cancel, swipe(200f, 79.68f).last)
        assertEquals(listOf(KNOWN), swipe(200f, 80f).commits)
        assertEquals(listOf(KNOWN), swipe(200f, 80.32f).commits)
        assertEquals(emptyList<Any>(), swipe(300f, -79.68f).commits)
        assertEquals(listOf(REVIEW), swipe(300f, -80f).commits)
        assertEquals(listOf(REVIEW), swipe(300f, -80.32f).commits)
    }

    @Test fun equivalentDpInputDecidesTheSameAtEveryDensity() { // GST-08 density
        listOf(1f, 2f, 2.625f, 3.5f).forEach { density ->
            assertEquals("$density", emptyList<Any>(), swipe(200f, 79.68f, density).commits)
            assertEquals("$density", listOf(KNOWN), swipe(200f, 80f, density).commits)
            assertEquals("$density", listOf(REVIEW), swipe(300f, -80.32f, density).commits)
        }
    }

    @Test fun axisIsChosenOnlyAfterTenUnits() { // GST-02
        Gesture().apply {
            down(200f); move(206f, 310f) // larger move is exactly 10: no axis yet
            move(290f, 310f); up(290f, 310f)
            assertEquals("horizontal once it dominates past 10", listOf(KNOWN), commits)
        }
        Gesture().apply {
            down(200f); move(211f, 311f) // dx = dy past 10: vertical, not horizontal
            move(300f, 311f); up(300f, 311f)
            assertEquals(emptyList<Any>(), commits)
        }
    }

    @Test fun verticalFirstNeverClassifies() { // GST-03
        Gesture().apply {
            down(290f); move(295f, 330f); move(480f, 340f)
            assertEquals("a vertical gesture never moves the card", SwipeVisual.REST, visual)
            up(480f, 340f)
            assertEquals(emptyList<Any>(), commits)
            assertTrue(peeks.isEmpty())
        }
    }

    @Test fun frameExitCommitsOnce() { // GST-04, GST-05
        Gesture().apply {
            down(290f); move(510f)
            assertEquals("the frame edge completes before release", listOf(KNOWN), commits)
            assertEquals(SwipeVisual.REST, visual)
            move(80f); up(80f)
            assertEquals("later moves and the release are swallowed", listOf(KNOWN), commits)
            assertTrue(outcomes.none { it == GestureOutcome.Tap })
            assertEquals(GestureState.Idle, state)
        }
        Gesture().apply { down(290f); move(70f); assertEquals(listOf(REVIEW), commits) }
        Gesture().apply {
            down(470f); move(495f) // short drag out of the frame
            assertEquals(GestureOutcome.Cancel, last)
            move(600f); up(600f)
            assertEquals(emptyList<Any>(), commits)
        }
        Gesture().apply { down(290f); move(489f); assertEquals("within touch tolerance of the edge", listOf(KNOWN), commits) }
    }

    @Test fun secondPointerCannotFinishFirst() { // GST-06
        Gesture().apply {
            down(200f)
            down(300f, id = 2, primary = false); move(600f, id = 2); up(600f, id = 2)
            assertEquals(emptyList<Any>(), commits)
            move(290f); up(290f)
            assertEquals(listOf(KNOWN), commits)
        }
        Gesture().apply {
            down(200f); move(230f)
            down(250f, id = 2); up(250f, id = 2) // a second "primary" down while tracking is ignored too
            up(230f)
            assertEquals(emptyList<Any>(), commits)
        }
    }

    @Test fun cancelNeverCompletes() { // GST-07
        Gesture().apply {
            down(200f); move(300f)
            cancel(id = 2)
            assertEquals("another pointer's cancel is ignored", emptyList<Any>(), commits)
            cancel()
            assertEquals(GestureOutcome.Cancel, last)
            assertEquals(GestureState.Idle, state)
            up(300f)
            assertEquals(emptyList<Any>(), commits)
        }
    }

    @Test fun largeDragIsLimitedToFortyFivePercentAndEightDegrees() { // GST-08
        Gesture().apply {
            down(110f); move(480f)
            assertEquals(144f, visual.shift, 0.001f)
            assertEquals(8f, visual.rotation, 0.001f)
            assertEquals(KNOWN, visual.stamp)
            assertTrue(visual.stampStrong)
            up(480f)
            assertEquals(listOf(KNOWN), commits)
        }
        Gesture().apply {
            down(300f); move(250f)
            assertEquals(-32.5f, visual.shift, 0.001f)
            assertEquals(-2f, visual.rotation, 0.001f)
            assertEquals(REVIEW, visual.stamp)
            assertTrue("below the threshold the stamp is faint", !visual.stampStrong)
        }
    }

    @Test fun dragDoesNotOpenPhoto() { // GST-09
        Gesture().apply {
            down(200f); move(230f); move(200f); up(200f)
            assertEquals("a drag that came back is a cancel, not a tap", GestureOutcome.Cancel, last)
        }
        Gesture().apply {
            down(200f); move(205f); up(205f)
            assertEquals(GestureOutcome.Tap, last)
        }
    }

    @Test fun heldRightPastThresholdPeeksWithoutSaving() { // FR-26, AC-25
        Gesture().apply {
            down(200f); move(300f)
            assertEquals(listOf(PeekChange.SHOW), peeks)
            assertEquals(GestureOutcome.Continue, last)
            move(320f)
            assertEquals("still one preview while held", listOf(PeekChange.SHOW), peeks)
            assertEquals(emptyList<Any>(), commits)
        }
    }

    @Test fun releaseWhilePeekingCommitsKnown() {
        Gesture().apply {
            down(200f); move(300f); up(320f)
            assertEquals(listOf(KNOWN), commits)
            assertEquals(listOf(PeekChange.SHOW, PeekChange.HIDE), peeks)
        }
    }

    @Test fun dragBackFromPeekCancels() {
        Gesture().apply {
            down(200f); move(300f); move(210f)
            assertEquals(listOf(PeekChange.SHOW, PeekChange.HIDE), peeks)
            up(210f)
            assertEquals(GestureOutcome.Cancel, last)
            assertEquals(emptyList<Any>(), commits)
        }
    }

    @Test fun farLeftFromPeekCommitsReview() {
        Gesture().apply {
            down(300f); move(400f); move(200f)
            assertEquals(listOf(PeekChange.SHOW, PeekChange.HIDE), peeks)
            up(200f)
            assertEquals(listOf(REVIEW), commits)
        }
    }

    @Test fun leftDragNeverPeeks() {
        Gesture().apply {
            down(300f); move(180f); up(180f)
            assertTrue(peeks.isEmpty())
            assertEquals(listOf(REVIEW), commits)
        }
    }

    @Test fun peekClosesOnCancelAndFrameExit() {
        Gesture().apply {
            down(200f); move(300f); cancel()
            assertEquals(listOf(PeekChange.SHOW, PeekChange.HIDE), peeks)
            assertEquals(emptyList<Any>(), commits)
        }
        Gesture().apply {
            down(290f); move(400f); move(520f)
            assertEquals(listOf(PeekChange.SHOW, PeekChange.HIDE), peeks)
            assertEquals(listOf(KNOWN), commits)
        }
    }
}
