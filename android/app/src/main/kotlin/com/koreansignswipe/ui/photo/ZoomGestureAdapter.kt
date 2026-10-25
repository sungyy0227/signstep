package com.koreansignswipe.ui.photo

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize

/**
 * Two fingers pinch, one finger moves a zoomed photo. Only [onChange] is called: the viewer's gestures
 * never reach the learning deck underneath, so they can never classify (GST-10).
 */
fun Modifier.zoomGestures(size: () -> IntSize, current: () -> ZoomState, onChange: (ZoomState) -> Unit): Modifier =
    pointerInput(Unit) {
        detectTransformGestures { _, pan, zoomChange, _ ->
            val (width, height) = size().let { it.width.toFloat() to it.height.toFloat() }
            onChange(current().pinch(zoomChange, width, height).pan(pan.x, pan.y, width, height))
        }
    }
