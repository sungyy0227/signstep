package com.koreansignswipe.ui.photo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes

private val ViewerBackground = Color(0xFF15171A)
private val ViewerLabel = Color(0xFFC8CCD2)

/**
 * SC-09 (`.photo-dialog`): the whole photo on a dark ground, 100–400 % with pinch, drag and
 * Zoom out · Reset view · Zoom in. Closing (button or Back) only closes the viewer; the screen
 * underneath keeps its card and nothing is classified (GST-10).
 */
/**
 * The screen under an open [PhotoViewer]: like the prototype's modal dialog, nothing there can be reached
 * by TalkBack while the photo covers it (the viewer itself takes every touch).
 */
fun Modifier.underPhotoViewer(open: Boolean): Modifier = if (open) clearAndSetSemantics {} else this

@Composable
fun PhotoViewer(photo: AssetId, description: String, onClose: () -> Unit) {
    var zoom by rememberSaveable(photo, stateSaver = ZoomSaver) { mutableStateOf(ZoomState()) }
    var canvas by androidx.compose.runtime.remember { mutableStateOf(IntSize.Zero) }
    fun update(next: ZoomState) { zoom = next.clamp(canvas.width.toFloat(), canvas.height.toFloat()) }
    BackHandler(onBack = onClose)
    // The viewer takes every touch so nothing reaches the deck underneath.
    Column(Modifier.fillMaxSize().background(ViewerBackground).testTag("photo-viewer")
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        Row(Modifier.fillMaxWidth().heightIn(min = SignSwipeSizes.appBar).padding(start = 8.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ViewerIcon(SignIcons.close, stringResource(R.string.close_photo), onClose)
            Text(stringResource(R.string.photo_title), style = MaterialTheme.typography.titleSmall, color = Color.White,
                modifier = Modifier.weight(1f).padding(start = 4.dp))
            val percent = zoom.percent
            val spoken = stringResource(R.string.zoom_percent_description, percent)
            Text(stringResource(R.string.zoom_percent, percent), style = MaterialTheme.typography.labelMedium, color = ViewerLabel,
                modifier = Modifier.padding(end = 14.dp).semantics { contentDescription = spoken })
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(androidx.compose.ui.graphics.RectangleShape)
                .onSizeChanged { canvas = it }
                .testTag("zoom-canvas")
                .zoomGestures({ canvas }, { zoom }, ::update),
        ) {
            SceneImage(photo, description, Modifier.matchParentSize(), contentScale = ContentScale.Fit, sampleSize = 1,
                background = ViewerBackground,
                imageModifier = Modifier.graphicsLayer {
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.offsetX
                    translationY = zoom.offsetY
                })
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)) {
            ZoomButton(SignIcons.minus, stringResource(R.string.zoom_out), zoom.scale > ZoomState.MIN) { update(zoom.changeBy(-ZoomState.STEP)) }
            ZoomButton(SignIcons.repeat, stringResource(R.string.zoom_reset), true) { update(zoom.reset()) }
            ZoomButton(SignIcons.plus, stringResource(R.string.zoom_in), zoom.scale < ZoomState.MAX) { update(zoom.changeBy(ZoomState.STEP)) }
        }
    }
}

@Composable
private fun ViewerIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(SignSwipeSizes.minTouch).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = description; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(SignSwipeSizes.icon)) }
}

/** `.zoom-controls .round-action.ink`: a white ring with the label under it. */
@Composable
private fun ZoomButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(Modifier.widthIn(min = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.size(56.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .border(2.dp, Color.White.copy(alpha = if (enabled) 1f else 0.4f), androidx.compose.foundation.shape.CircleShape)
                .clickable(enabled = enabled, onClick = onClick)
                .semantics { contentDescription = label; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(22.dp)) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.clearAndSetSemantics {})
    }
}

private val ZoomSaver = androidx.compose.runtime.saveable.listSaver<ZoomState, Float>(
    save = { listOf(it.scale, it.offsetX, it.offsetY) },
    restore = { ZoomState(it[0], it[1], it[2]) },
)
