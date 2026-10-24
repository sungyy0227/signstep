package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.GestureConfig
import com.koreansignswipe.domain.model.GestureDecision
import com.koreansignswipe.domain.model.GestureOutcome
import com.koreansignswipe.domain.model.GestureSample
import com.koreansignswipe.domain.model.GestureState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.PeekChange
import com.koreansignswipe.domain.model.SwipeAxis
import com.koreansignswipe.domain.model.SwipeVisual
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure swipe decisions (PRD 6.2/6.3, same rules as src/swipe.js). One primary pointer is tracked;
 * the first axis is fixed after [GestureConfig.axisSlop]; a horizontal move of at least a quarter of
 * the card that beats the vertical move is valid. Valid on release, or at the fixed app frame edge
 * (once), commits: right KNOWN, left REVIEW. Holding a valid right swipe shows the meaning preview.
 */
object SwipePolicy {
    fun reduce(state: GestureState, sample: GestureSample, config: GestureConfig): GestureDecision = when (state) {
        GestureState.Idle -> start(sample)
        is GestureState.Finished ->
            // Swallow the rest of a pointer whose swipe already completed at the frame edge.
            if (sample.pointerId == state.pointerId && (sample is GestureSample.Up || sample is GestureSample.Cancel)) rest(GestureState.Idle)
            else rest(state)
        is GestureState.Tracking -> track(state, sample, config)
    }

    private fun start(sample: GestureSample): GestureDecision =
        if (sample is GestureSample.Down && sample.primary) {
            rest(GestureState.Tracking(sample.pointerId, sample.x, sample.y, 0f, 0f, null, sample.cardWidth, sample.frame, peeking = false))
        } else {
            rest(GestureState.Idle)
        }

    private fun track(state: GestureState.Tracking, sample: GestureSample, config: GestureConfig): GestureDecision {
        if (sample.pointerId != state.pointerId) return GestureDecision(state, GestureOutcome.Continue, visual(state, config))
        return when (sample) {
            is GestureSample.Down -> GestureDecision(state, GestureOutcome.Continue, visual(state, config))
            is GestureSample.Cancel -> finish(state, GestureOutcome.Cancel, GestureState.Idle)
            is GestureSample.Move -> {
                val moved = moved(state, sample.x, sample.y, config)
                if (outside(moved, sample.x, sample.y, config)) finish(moved, commitOrCancel(moved), GestureState.Finished(moved.pointerId))
                else {
                    val peeking = ready(moved) && moved.dx > 0
                    val next = moved.copy(peeking = peeking)
                    GestureDecision(next, GestureOutcome.Continue, visual(next, config), peekChange(state.peeking, peeking))
                }
            }
            is GestureSample.Up -> {
                val moved = moved(state, sample.x, sample.y, config)
                val outcome = when {
                    ready(moved) -> commit(moved)
                    // A tap may open the photo only if the finger never really moved (PRD 6.2).
                    moved.axis == null && max(abs(moved.dx), abs(moved.dy)) <= config.tapSlop -> GestureOutcome.Tap
                    else -> GestureOutcome.Cancel
                }
                finish(moved, outcome, GestureState.Idle)
            }
        }
    }

    private fun moved(state: GestureState.Tracking, x: Float, y: Float, config: GestureConfig): GestureState.Tracking {
        val dx = x - state.startX
        val dy = y - state.startY
        val axis = state.axis ?: if (max(abs(dx), abs(dy)) > config.axisSlop) {
            if (abs(dx) > abs(dy)) SwipeAxis.HORIZONTAL else SwipeAxis.VERTICAL
        } else null
        return state.copy(dx = dx, dy = dy, axis = axis)
    }

    /** The finger has reached the app frame; a touch cannot go past the screen edge, hence the tolerance. */
    private fun outside(state: GestureState.Tracking, x: Float, y: Float, config: GestureConfig): Boolean {
        val f = state.frame
        val t = config.edgeTolerance
        return x <= f.left + t || x >= f.right - t || y <= f.top + t || y >= f.bottom - t
    }

    private fun ready(state: GestureState.Tracking): Boolean =
        state.axis == SwipeAxis.HORIZONTAL && abs(state.dx) >= state.cardWidth * GestureConfig.THRESHOLD && abs(state.dx) > abs(state.dy)

    private fun commit(state: GestureState.Tracking) =
        GestureOutcome.Commit(if (state.dx > 0) LearningStatus.KNOWN else LearningStatus.REVIEW)

    private fun commitOrCancel(state: GestureState.Tracking): GestureOutcome = if (ready(state)) commit(state) else GestureOutcome.Cancel

    /** Every end closes an open preview and puts the card back. */
    private fun finish(state: GestureState.Tracking, outcome: GestureOutcome, next: GestureState) =
        GestureDecision(next, outcome, SwipeVisual.REST, if (state.peeking) PeekChange.HIDE else PeekChange.NONE)

    private fun visual(state: GestureState.Tracking, config: GestureConfig): SwipeVisual {
        if (state.axis != SwipeAxis.HORIZONTAL) return SwipeVisual.REST
        val limit = state.cardWidth * GestureConfig.MAX_SHIFT
        return SwipeVisual(
            shift = (state.dx * GestureConfig.SHIFT_FACTOR).coerceIn(-limit, limit),
            rotation = (state.dx / config.rotationDivisor).coerceIn(-GestureConfig.MAX_ROTATION, GestureConfig.MAX_ROTATION),
            stamp = if (state.dx > 0) LearningStatus.KNOWN else LearningStatus.REVIEW,
            stampStrong = ready(state),
        )
    }

    private fun peekChange(before: Boolean, after: Boolean) = when {
        !before && after -> PeekChange.SHOW
        before && !after -> PeekChange.HIDE
        else -> PeekChange.NONE
    }

    private fun rest(state: GestureState) = GestureDecision(state, GestureOutcome.Continue, SwipeVisual.REST)
}
