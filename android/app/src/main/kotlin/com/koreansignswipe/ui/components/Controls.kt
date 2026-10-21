package com.koreansignswipe.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Tone { Review, Known, Ink }

/** 68dp round button with its label under it; left/REVIEW orange, right/KNOWN green (`.round-action`). */
@Composable
fun RoundAction(
    label: String,
    description: String,
    tone: Tone,
    enabled: Boolean,
    onClick: () -> Unit,
    glyph: @Composable (Color) -> Unit,
) {
    val colors = SignSwipeTheme.colors
    val accent = when (tone) {
        Tone.Review -> colors.review
        Tone.Known -> colors.known
        Tone.Ink -> colors.ink
    }
    val filled = tone != Tone.Review
    Column(
        Modifier.widthIn(min = 88.dp).alpha(if (enabled) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(SignSwipeSizes.roundButton)
                .then(if (filled) Modifier.cardShadow(SignSwipeTheme.shapes.round, colors, 6.dp) else Modifier)
                .clip(SignSwipeTheme.shapes.round)
                .background(if (filled) accent else colors.bg)
                .border(2.dp, accent, SignSwipeTheme.shapes.round)
                .clickable(enabled = enabled, onClick = onClick)
                .semantics { contentDescription = description; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) { glyph(if (filled) colors.bg else accent) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = accent, textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics {})
    }
}

@Composable
fun RoundIcon(icon: ImageVector, tint: Color) =
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(SignSwipeSizes.roundIcon))

/** Full-width pill button (`.primary` / `.secondary`). */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, secondary: Boolean = false) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.pill
    Box(
        modifier.fillMaxWidth().heightIn(min = SignSwipeSizes.primaryButton).clip(shape)
            .then(if (secondary) Modifier.border(BorderStroke(2.dp, colors.border), shape) else Modifier.background(colors.ink))
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (secondary) colors.ink else colors.bg, textAlign = TextAlign.Center)
    }
}

/** Plain text action (`.text-btn`). */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
               color: Color = SignSwipeTheme.colors.text2, underline: Boolean = false) {
    Box(
        modifier.heightIn(min = SignSwipeSizes.minTouch).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = color,
            textDecoration = if (underline) TextDecoration.Underline else null)
    }
}

/** Header row with an optional leading icon button (`.appbar`). */
@Composable
fun AppBar(title: String, leading: (@Composable () -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = SignSwipeSizes.appBar).padding(start = 8.dp, end = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading() else Spacer(Modifier.size(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = SignSwipeTheme.colors.ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp))
        trailing()
    }
}

@Composable
fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        Modifier.size(SignSwipeSizes.minTouch).clip(SignSwipeTheme.shapes.round)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = SignSwipeTheme.colors.ink, modifier = Modifier.size(SignSwipeSizes.icon)) }
}

/** Learned (green) and to-review (orange) shares of [total] (`.bar`). */
@Composable
fun ProgressBar(known: Int, review: Int, total: Int, description: String, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    Row(modifier.fillMaxWidth().height(SignSwipeSizes.barHeight).clip(SignSwipeTheme.shapes.pill).background(colors.line)
        .semantics { contentDescription = description }) {
        if (total > 0 && known > 0) Box(Modifier.weight(known.toFloat()).fillMaxHeight().background(colors.known))
        if (total > 0 && review > 0) Box(Modifier.weight(review.toFloat()).fillMaxHeight().background(colors.review))
        val rest = if (total > 0) total - known - review else 1
        if (rest > 0) Spacer(Modifier.weight(rest.toFloat()))
    }
}

/** Category learned meter (`.meter`). */
@Composable
fun Meter(done: Int, total: Int, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    Row(modifier.fillMaxWidth().height(SignSwipeSizes.barHeight).clip(SignSwipeTheme.shapes.pill).background(colors.lineSoft)) {
        if (done > 0) Box(Modifier.weight(done.toFloat()).fillMaxHeight().background(colors.known))
        if (total - done > 0) Spacer(Modifier.weight((total - done).toFloat()))
    }
}

/** Save/read failure with optional Retry/Cancel (`.error`). */
@Composable
fun ErrorNotice(message: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    val colors = SignSwipeTheme.colors
    Column(modifier.fillMaxWidth().padding(vertical = 10.dp).clip(SignSwipeTheme.shapes.notice).background(colors.reviewSoft)
        .padding(horizontal = 14.dp, vertical = 13.dp).semantics { role = Role.Image }) {
        Text(message, style = MaterialTheme.typography.labelMedium, color = colors.errorInk)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), content = actions)
    }
}

/** Informational note (`.toast`). */
@Composable
fun InfoNotice(message: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    val colors = SignSwipeTheme.colors
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp).clip(SignSwipeTheme.shapes.notice).background(colors.knownSoft)
        .padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(message, style = MaterialTheme.typography.labelMedium, color = colors.knownInk)
        action()
    }
}

/**
 * A bundled scene photo, decoded off the main thread at a reduced size. The path follows the
 * `scenes` entries of catalog/cards.json, which the data adapter validates.
 */
@Composable
fun SceneImage(
    asset: AssetId,
    description: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
) {
    val assets = LocalContext.current.assets
    val bitmap by produceState<ImageBitmap?>(null, asset) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                assets.open("scenes/${asset.value}.jpg").use { stream ->
                    BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    Box(modifier.background(SignSwipeTheme.colors.back).testTag("scene-${asset.value}")) {
        bitmap?.let { Image(it, description, contentScale = contentScale, alignment = alignment, modifier = Modifier.matchParentSize()) }
    }
}
