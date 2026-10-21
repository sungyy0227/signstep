package com.koreansignswipe.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow

/** The photo keeps the sign in view like `object-position: center 30%`. */
private val SignFocus = BiasAlignment(0f, -0.4f)

/**
 * The current photo on top of up to two real next photos (`.card-deck`). The back cards are
 * decorative and hidden from accessibility; nothing in the deck carries the answer.
 */
@Composable
fun CardDeck(deck: List<DeckCard>, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    val density = LocalDensity.current
    Box(modifier) {
        deck.drop(1).take(2).forEachIndexed { index, card ->
            val depth = index + 1
            Box(
                Modifier.fillMaxSize().zIndex(3f - depth).testTag("deck-preview")
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        translationY = with(density) { (if (depth == 1) 14.dp else 26.dp).toPx() }
                        scaleX = if (depth == 1) 0.95f else 0.9f
                        scaleY = scaleX
                        alpha = if (depth == 1) 0.55f else 0.3f
                    }
                    .clip(shapes.card).clearAndSetSemantics {},
            ) { SceneImage(card.photo, null, Modifier.matchParentSize(), alignment = SignFocus) }
        }
        deck.firstOrNull()?.let { front ->
            Box(Modifier.fillMaxSize().zIndex(3f).testTag("deck-front").cardShadow(shapes.card, colors).clip(shapes.card)) {
                SceneImage(front.photo, stringResource(R.string.sign_photo_description), Modifier.matchParentSize(), alignment = SignFocus)
                Text(front.location ?: stringResource(R.string.scene_fallback_location), style = MaterialTheme.typography.labelSmall,
                    color = colors.ink, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(shapes.tag)
                        .background(colors.bg).padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
    }
}
