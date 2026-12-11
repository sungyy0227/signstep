package com.koreansignswipe.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.koreansignswipe.ui.theme.Hue
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Tone { Review, Known, Ink }

/**
 * 68dp round button with its label under it (`.round-action`): REVIEW is a soft red disc with a red
 * glyph, KNOWN a green disc with a white glyph and a green glow, Ink a near-black disc.
 */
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
    val (disc, glyphTint, labelColor) = when (tone) {
        Tone.Review -> Triple(colors.reviewSoft, colors.review, colors.reviewDeep)
        Tone.Known -> Triple(colors.known, colors.raised, colors.knownInk)
        Tone.Ink -> Triple(colors.ink, colors.raised, colors.ink)
    }
    Column(
        Modifier.widthIn(min = 88.dp).alpha(if (enabled) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(SignSwipeSizes.roundButton)
                .then(if (tone == Tone.Known) Modifier.shadow(8.dp, SignSwipeTheme.shapes.round, clip = false,
                    ambientColor = colors.known.copy(alpha = 0.28f), spotColor = colors.known.copy(alpha = 0.28f)) else Modifier)
                .clip(SignSwipeTheme.shapes.round)
                .background(disc)
                .clickable(enabled = enabled, onClick = onClick)
                .semantics { contentDescription = description; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) { glyph(glyphTint) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = labelColor, textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics {})
    }
}

@Composable
fun RoundIcon(icon: ImageVector, tint: Color) =
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(SignSwipeSizes.roundIcon))

/** Full-width 56dp button (`.primary` blue / `.secondary` grey card / `.secondary.review` soft red). */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, secondary: Boolean = false,
               review: Boolean = false, icon: ImageVector? = null, tonal: Boolean = false) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.notice
    val (fill, ink) = when {
        review -> colors.reviewSoft to colors.reviewDeep
        tonal -> colors.accentSoft to colors.accentInk
        secondary -> colors.surface to colors.ink
        else -> colors.accent to colors.raised
    }
    // Disabled dims the colours, not a graphics layer: on Android 8 a layer whose alpha changed after the first
    // frame dropped the fill drawn under it, leaving a white button (ButtonPaintTest).
    val dim = if (enabled) 1f else 0.4f
    Box(
        modifier.fillMaxWidth().heightIn(min = SignSwipeSizes.primaryButton).clip(shape)
            .background(fill.copy(alpha = fill.alpha * dim))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = ink.copy(alpha = ink.alpha * dim), modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = ink.copy(alpha = ink.alpha * dim),
                textAlign = TextAlign.Center)
        }
    }
}

/** A feature's icon on its soft hue in a rounded square: the visual anchor of tiles, rows and section titles. */
@Composable
fun IconBadge(icon: ImageVector, hue: Hue, size: Dp = 36.dp) =
    Box(Modifier.size(size).clip(SignSwipeTheme.shapes.tag).background(hue.soft), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = hue.ink, modifier = Modifier.size(size / 2))
    }

/** A settings-style section title with its badge. */
@Composable
fun SectionTitle(icon: ImageVector, hue: Hue, text: String, modifier: Modifier = Modifier) =
    Row(modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IconBadge(icon, hue, 30.dp)
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = SignSwipeTheme.colors.ink)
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
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = SignSwipeTheme.colors.ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp))
        trailing()
    }
}

@Composable
fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        Modifier.size(SignSwipeSizes.minTouch).clip(SignSwipeTheme.shapes.round).alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = SignSwipeTheme.colors.ink, modifier = Modifier.size(SignSwipeSizes.icon)) }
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
        Text(message, style = MaterialTheme.typography.labelMedium, color = colors.knownDeep)
        action()
    }
}

/**
 * A bundled scene photo, decoded off the main thread at 1/[sampleSize] size (the full photo viewer
 * uses 1). The path follows the `scenes` entries of catalog/cards.json, which the data adapter validates.
 * Reduced photos come from [SceneBitmaps] when they were decoded before, so a card moving to the front
 * shows its picture at once, never an empty card or the previous sign's picture.
 */
@Composable
fun SceneImage(
    asset: AssetId,
    description: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    sampleSize: Int = 2,
    background: Color = SignSwipeTheme.colors.back,
    imageModifier: Modifier = Modifier,
    attempt: Int = 0,
    onFailure: (() -> Unit)? = null,
) {
    val assets = LocalContext.current.assets
    var bitmap by remember(asset, sampleSize, attempt) { mutableStateOf(SceneBitmaps.get(asset, sampleSize)) }
    LaunchedEffect(asset, sampleSize, attempt) {
        if (bitmap != null) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                assets.open("scenes/${asset.value}.jpg").use { stream ->
                    BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })?.asImageBitmap()
                }
            }.getOrNull()?.also { SceneBitmaps.put(asset, sampleSize, it) }
        }
        if (bitmap == null) onFailure?.invoke()
    }
    Box(modifier.background(background).testTag("scene-${asset.value}")) {
        bitmap?.let {
            Image(it, description, contentScale = contentScale, alignment = alignment,
                modifier = Modifier.matchParentSize().testTag("scene-image-${asset.value}").then(imageModifier))
        }
    }
}

/**
 * Recently decoded reduced photos, at most [MAX_BYTES] (a few deck cards). Full-size viewer photos are
 * never kept. Only the photo pixels live here; nothing goes into saved state (GST-12).
 */
private object SceneBitmaps {
    private const val MAX_BYTES = 12 * 1024 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun get(asset: AssetId, sampleSize: Int): ImageBitmap? = if (sampleSize > 1) cache.get(key(asset, sampleSize)) else null

    fun put(asset: AssetId, sampleSize: Int, bitmap: ImageBitmap) {
        if (sampleSize > 1) cache.put(key(asset, sampleSize), bitmap)
    }

    private fun key(asset: AssetId, sampleSize: Int) = "${asset.value}@$sampleSize"
}
