package com.koreansignswipe.photo

import com.koreansignswipe.ui.photo.ZoomState
import org.junit.Assert.assertEquals
import org.junit.Test

/** SC-09 zoom rules from the prototype: 100–400 %, 50 %p buttons, pan only inside the zoomed photo. */
class ZoomStateTest {
    private val canvas = 300f to 400f

    @Test fun buttonsStepFiftyPointsWithinOneToFour() {
        var zoom = ZoomState()
        assertEquals(100, zoom.percent)
        zoom = zoom.changeBy(-0.5f)
        assertEquals("never below 100 %", 1f, zoom.scale)
        repeat(7) { zoom = zoom.changeBy(0.5f) }
        assertEquals("never above 400 %", 4f, zoom.scale)
        zoom = zoom.changeBy(-0.5f)
        assertEquals(350, zoom.percent)
    }

    @Test fun panStaysInsideTheZoomedPhoto() {
        val flat = ZoomState().pan(50f, 50f, canvas.first, canvas.second)
        assertEquals("no pan at 100 %", 0f to 0f, flat.offsetX to flat.offsetY)
        val zoomed = ZoomState(scale = 2f).pan(1_000f, -1_000f, canvas.first, canvas.second)
        assertEquals("half the extra width and height at most", 150f to -200f, zoomed.offsetX to zoomed.offsetY)
    }

    @Test fun pinchScalesFromItsStartAndClamps() {
        val start = ZoomState(scale = 2f)
        assertEquals(3f, start.pinch(1.5f, canvas.first, canvas.second).scale)
        assertEquals(4f, start.pinch(9f, canvas.first, canvas.second).scale)
        assertEquals(1f, start.pinch(0.1f, canvas.first, canvas.second).scale)
    }

    @Test fun zoomingOutPullsThePhotoBackInside() {
        val panned = ZoomState(scale = 4f).pan(1_000f, 1_000f, canvas.first, canvas.second)
        val out = panned.changeBy(-2.5f).clamp(canvas.first, canvas.second)
        assertEquals(1.5f, out.scale)
        assertEquals(75f to 100f, out.offsetX to out.offsetY)
    }

    @Test fun resetReturnsToTheWholePhoto() {
        assertEquals(ZoomState(), ZoomState(scale = 3f, offsetX = 20f, offsetY = -10f).reset())
    }
}
