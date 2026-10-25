package com.koreansignswipe.ui.learning

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.GestureDecision
import com.koreansignswipe.domain.model.GestureOutcome
import com.koreansignswipe.domain.model.GestureState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.PeekChange
import com.koreansignswipe.domain.model.SwipeVisual
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow

/** The photo keeps the sign in view like `object-position: center 30%`. */
private val SignFocus = BiasAlignment(0f, -0.4f)

/**
 * The current photo on top of up to two real next photos (`.card-deck`). Only the front card takes
 * swipes; it follows the finger by dx × 0.65 within ±45% and tilts up to ±8° (from [SwipeVisual]), and
 * springs back when a swipe is cancelled. The back cards and the stamp are hidden from accessibility.
 */
@Composable
fun CardDeck(
    deck: List<DeckCard>,
    swipeEnabled: Boolean,
    frame: () -> Rect?,
    onSwipe: (LearningStatus) -> Unit,
    onPeek: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onOpenPhoto: () -> Unit = {},
    photo: PhotoStatus = PhotoStatus(),
) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    val density = LocalDensity.current
    var visual by remember { mutableStateOf(SwipeVisual.REST) }
    var dragging by remember { mutableStateOf(false) }
    val motion = if (dragging) snap<Float>() else tween(180)
    val shift by animateFloatAsState(visual.shift, motion, label = "shift")
    val rotation by animateFloatAsState(visual.rotation, motion, label = "rotation")
    Box(modifier) {
        deck.drop(1).take(2).forEachIndexed { index, card ->
            val depth = index + 1
            Box(
                Modifier.fillMaxSize().zIndex(3f - depth).testTag("deck-preview")
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        translationY = with(density) { (if (depth == 1) 13.dp else 26.dp).toPx() }
                        scaleX = if (depth == 1) 0.95f else 0.9f
                        scaleY = scaleX
                        alpha = if (depth == 1) 0.6f else 0.35f
                    }
                    .clip(shapes.deck).background(colors.back).clearAndSetSemantics {},
            ) { SceneImage(card.photo, null, Modifier.matchParentSize(), alignment = SignFocus) }
        }
        deck.firstOrNull()?.let { front ->
            Box(
                Modifier.fillMaxSize().zIndex(3f).testTag("deck-front")
                    .swipeToClassify(swipeEnabled && !photo.unavailable, frame) { decision ->
                        handle(decision, onSwipe, onPeek, onOpenPhoto) { v, d -> visual = v; dragging = d }
                    }
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 0.9f)
                        translationX = shift
                        rotationZ = rotation
                    }
                    .cardShadow(shapes.deck, colors).clip(shapes.deck).background(colors.surface),
            ) {
                if (photo.unavailable) {
                    PhotoError(photo, Modifier.matchParentSize())
                } else {
                    SceneImage(front.photo, stringResource(R.string.sign_photo_description), Modifier.matchParentSize(), alignment = SignFocus,
                        attempt = photo.attempt, onFailure = { photo.onFailed(front.cardId) })
                    if (front.isNew) {
                        Chip(stringResource(R.string.chip_new_word), colors.knownSoft, colors.knownInk, Modifier.align(Alignment.TopStart))
                    }
                    Chip(front.location ?: stringResource(R.string.scene_fallback_location), colors.raised, colors.ink,
                        Modifier.align(Alignment.BottomStart))
                    ExpandButton(swipeEnabled, onOpenPhoto, Modifier.align(Alignment.TopEnd))
                    visual.stamp?.let { Stamp(it, visual.stampStrong) }
                }
            }
        }
    }
}

private fun handle(
    decision: GestureDecision,
    onSwipe: (LearningStatus) -> Unit,
    onPeek: (Boolean) -> Unit,
    onTap: () -> Unit,
    show: (SwipeVisual, Boolean) -> Unit,
) {
    show(decision.visual, decision.state is GestureState.Tracking)
    when (decision.peek) {
        PeekChange.SHOW -> onPeek(true)
        PeekChange.HIDE -> onPeek(false)
        PeekChange.NONE -> Unit
    }
    when (val outcome = decision.outcome) {
        is GestureOutcome.Commit -> onSwipe(outcome.status)
        GestureOutcome.Tap -> onTap() // a tap (never a drag) opens the full photo, as the prototype's photo button
        else -> Unit
    }
}

/** ER-06 for the front photo: [unavailable] stops choices and zoom until Try again or Skip this sign. */
data class PhotoStatus(
    val unavailable: Boolean = false,
    val attempt: Int = 0,
    val enabled: Boolean = true,
    val onFailed: (com.koreansignswipe.domain.model.CardId) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSkip: () -> Unit = {},
)

/** `.photo-error`: eye icon, Image unavailable, Try again and Skip this sign. */
@Composable
private fun PhotoError(photo: PhotoStatus, modifier: Modifier) {
    val colors = SignSwipeTheme.colors
    androidx.compose.foundation.layout.Column(modifier.background(colors.surface).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        Icon(SignIcons.eye, contentDescription = null, tint = colors.muted, modifier = Modifier.size(28.dp))
        Text(stringResource(R.string.image_unavailable), style = MaterialTheme.typography.titleMedium, color = colors.ink)
        com.koreansignswipe.ui.components.PillButton(stringResource(R.string.try_again), photo.onRetry, enabled = photo.enabled, secondary = true)
        com.koreansignswipe.ui.components.TextAction(stringResource(R.string.skip_sign), photo.onSkip, enabled = photo.enabled)
    }
}

/** `.expand`: a white round button on the photo's top-right corner. */
@Composable
private fun ExpandButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.expand_photo)
    Box(
        modifier.padding(12.dp).size(40.dp).clip(SignSwipeTheme.shapes.round).background(colors.raised)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) { Icon(SignIcons.expand, contentDescription = null, tint = colors.ink, modifier = Modifier.size(20.dp)) }
}

/** `.photo-chip`: a small chip on the photo (New word on top, location at the bottom). */
@Composable
private fun Chip(text: String, background: Color, color: Color, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), fontWeight = FontWeight.SemiBold, color = color,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(12.dp).clip(SignSwipeTheme.shapes.tag).background(background).padding(horizontal = 10.dp, vertical = 5.dp))
}

/** `.drag-label`: the stamp on the edge the card leaves from, tilted against the card; faint below the threshold. */
@Composable
private fun BoxScope.Stamp(status: LearningStatus, strong: Boolean) {
    val colors = SignSwipeTheme.colors
    val known = status == LearningStatus.KNOWN
    val tone = if (known) colors.knownInk else colors.reviewInk
    Text(
        stringResource(if (known) R.string.stamp_known else R.string.stamp_review).uppercase(),
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, letterSpacing = 0.5.sp), fontWeight = FontWeight.ExtraBold,
        color = tone,
        modifier = Modifier.align(if (known) Alignment.TopStart else Alignment.TopEnd)
            .padding(start = 18.dp, end = 18.dp, top = 22.dp).zIndex(5f).clearAndSetSemantics {}
            .graphicsLayer { alpha = if (strong) 1f else 0.45f }
            .rotate(if (known) -10f else 10f)
            .border(3.dp, tone, SignSwipeTheme.shapes.tag).clip(SignSwipeTheme.shapes.tag).background(colors.raised)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
