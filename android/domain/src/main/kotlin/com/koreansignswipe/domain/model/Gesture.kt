package com.koreansignswipe.domain.model

/**
 * Swipe input in one pixel unit chosen by the adapter (PRD 6.2). Positions are window coordinates
 * that do not move with the dragged card; [frame] is the fixed app content area, not the card.
 */
data class GestureFrame(val left: Float, val top: Float, val right: Float, val bottom: Float)

sealed interface GestureSample {
    val pointerId: Long

    /** [primary] is false for a second finger; [cardWidth] is the photo card width. */
    data class Down(
        override val pointerId: Long,
        val x: Float,
        val y: Float,
        val cardWidth: Float,
        val frame: GestureFrame,
        val primary: Boolean = true,
    ) : GestureSample

    data class Move(override val pointerId: Long, val x: Float, val y: Float) : GestureSample

    data class Up(override val pointerId: Long, val x: Float, val y: Float) : GestureSample

    /** System cancel, lost pointer or window focus loss: never completes a swipe. */
    data class Cancel(override val pointerId: Long) : GestureSample
}

/** Distances in the same unit as the samples; see [forDensity]. */
data class GestureConfig(
    /** The first axis is chosen once the larger move exceeds this (10 logical units). */
    val axisSlop: Float,
    /** Up to this much movement a release is a tap that may open the photo (8 logical units). */
    val tapSlop: Float,
    /** Rotation is `dx / rotationDivisor` degrees (1° per 25 logical units). */
    val rotationDivisor: Float,
    /** A finger this close to the frame edge has left the frame (a touch cannot pass the screen edge). */
    val edgeTolerance: Float,
) {
    companion object {
        const val THRESHOLD = 0.25f
        const val SHIFT_FACTOR = 0.65f
        const val MAX_SHIFT = 0.45f
        const val MAX_ROTATION = 8f

        /** [density] = pixels per logical unit (dp), so the same physical gesture decides the same way. */
        fun forDensity(density: Float) = GestureConfig(
            axisSlop = 10f * density, tapSlop = 8f * density, rotationDivisor = 25f * density, edgeTolerance = 2f * density,
        )
    }
}

enum class SwipeAxis { HORIZONTAL, VERTICAL }

sealed interface GestureState {
    data object Idle : GestureState

    data class Tracking(
        val pointerId: Long,
        val startX: Float,
        val startY: Float,
        val dx: Float,
        val dy: Float,
        val axis: SwipeAxis?,
        val cardWidth: Float,
        val frame: GestureFrame,
        val peeking: Boolean,
    ) : GestureState

    /** The swipe was already completed at the frame edge; the rest of this pointer is swallowed. */
    data class Finished(val pointerId: Long) : GestureState
}

/** Where the card is drawn; the stamp is weak below the threshold. */
data class SwipeVisual(val shift: Float, val rotation: Float, val stamp: LearningStatus?, val stampStrong: Boolean) {
    companion object {
        val REST = SwipeVisual(0f, 0f, null, false)
    }
}

sealed interface GestureOutcome {
    data object Continue : GestureOutcome
    data object Cancel : GestureOutcome
    data class Commit(val status: LearningStatus) : GestureOutcome
    data object Tap : GestureOutcome
}

/** The right-swipe meaning preview opens or closes; it never saves anything (FR-26). */
enum class PeekChange { NONE, SHOW, HIDE }

data class GestureDecision(
    val state: GestureState,
    val outcome: GestureOutcome,
    val visual: SwipeVisual,
    val peek: PeekChange = PeekChange.NONE,
)
