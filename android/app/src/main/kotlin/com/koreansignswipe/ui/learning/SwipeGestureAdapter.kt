package com.koreansignswipe.ui.learning

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.koreansignswipe.domain.model.GestureConfig
import com.koreansignswipe.domain.model.GestureDecision
import com.koreansignswipe.domain.model.GestureFrame
import com.koreansignswipe.domain.model.GestureSample
import com.koreansignswipe.domain.model.GestureState
import com.koreansignswipe.domain.model.SwipeAxis
import com.koreansignswipe.domain.policy.SwipePolicy

/**
 * Connects Compose pointer input on the photo card to the pure [SwipePolicy]. Positions are window
 * coordinates of the (unmoved) card container, so the dragged card never becomes the frame; [frame]
 * is the fixed learning screen in window coordinates; dp become px through [GestureConfig.forDensity].
 * A pointer cancelled by the system (or this input ending) cancels the swipe, never completes it.
 */
@Composable
fun Modifier.swipeToClassify(enabled: Boolean, frame: () -> Rect?, onDecision: (GestureDecision) -> Unit): Modifier {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentFrame by rememberUpdatedState(frame)
    val currentDecision by rememberUpdatedState(onDecision)
    return this
        .onGloballyPositioned { coordinates = it }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            val config = GestureConfig.forDensity(density)
            var state: GestureState = GestureState.Idle
            fun feed(sample: GestureSample) {
                val decision = SwipePolicy.reduce(state, sample, config)
                state = decision.state
                currentDecision(decision)
            }
            try {
                awaitEachGesture {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val coords = coordinates ?: continue
                        val bounds = currentFrame() ?: continue
                        val gestureFrame = GestureFrame(bounds.left, bounds.top, bounds.right, bounds.bottom)
                        for (change in event.changes) {
                            val at = coords.localToWindow(change.position)
                            val id = change.id.value
                            val sample = when {
                                change.changedToDownIgnoreConsumed() ->
                                    if (change.isConsumed) null else GestureSample.Down(id, at.x, at.y, coords.size.width.toFloat(), gestureFrame)
                                // A release that something else already consumed is a system cancel (ACTION_CANCEL).
                                change.changedToUpIgnoreConsumed() ->
                                    if (change.isConsumed) GestureSample.Cancel(id) else GestureSample.Up(id, at.x, at.y)
                                change.pressed && change.positionChangeIgnoreConsumed() != Offset.Zero ->
                                    GestureSample.Move(id, at.x, at.y)
                                else -> null
                            } ?: continue
                            feed(sample)
                            val tracking = state as? GestureState.Tracking
                            // A horizontal swipe owns the pointer; a vertical one is left to scrolling.
                            if (tracking?.pointerId == id && tracking.axis == SwipeAxis.HORIZONTAL) change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                }
            } finally {
                (state as? GestureState.Tracking)?.let { feed(GestureSample.Cancel(it.pointerId)) }
            }
        }
}
