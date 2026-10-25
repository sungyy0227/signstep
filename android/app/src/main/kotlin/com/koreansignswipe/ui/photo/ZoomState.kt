package com.koreansignswipe.ui.photo

/**
 * SC-09 zoom of the full photo, as in the prototype: 1.0–4.0 (100–400 %), buttons step 0.5, and the
 * photo can only move as far as its zoomed edges ([offsetX]/[offsetY] are px from the centre).
 */
data class ZoomState(val scale: Float = MIN, val offsetX: Float = 0f, val offsetY: Float = 0f) {
    val percent: Int get() = Math.round(scale * 100)

    fun changeBy(delta: Float): ZoomState = copy(scale = (scale + delta).coerceIn(MIN, MAX))

    fun reset(): ZoomState = ZoomState()

    /** [factor] is the finger distance now / at the start of the pinch, applied to this start state. */
    fun pinch(factor: Float, width: Float, height: Float): ZoomState = copy(scale = (scale * factor).coerceIn(MIN, MAX)).clamp(width, height)

    fun pan(dx: Float, dy: Float, width: Float, height: Float): ZoomState = copy(offsetX = offsetX + dx, offsetY = offsetY + dy).clamp(width, height)

    /** Keeps the photo covering the canvas: at most half the extra size in each direction. */
    fun clamp(width: Float, height: Float): ZoomState {
        val maxX = width * (scale - 1) / 2
        val maxY = height * (scale - 1) / 2
        return copy(offsetX = offsetX.coerceIn(-maxX, maxX), offsetY = offsetY.coerceIn(-maxY, maxY))
    }

    companion object {
        const val MIN = 1f
        const val MAX = 4f
        const val STEP = 0.5f
    }
}
