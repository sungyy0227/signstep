package com.koreansignswipe.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow

/**
 * Phase 4 entry into SC-04: shows the saved session's current photo, position and progress.
 * No meaning, no choice buttons and no back cards yet; those are Phase 5/6.
 */
@Composable
fun LearningScreen(viewModel: LearningViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Column(Modifier.fillMaxSize()) {
        AppBar(
            state.categoryName ?: stringResource(R.string.learning_review_title),
            leading = { IconAction(SignIcons.close, stringResource(R.string.close_learning), viewModel::close) },
        ) {
            if (state.total > 0) {
                val description = stringResource(R.string.sign_count_description, state.index, state.total)
                Text(stringResource(R.string.sign_count, state.index, state.total), style = MaterialTheme.typography.labelMedium,
                    color = colors.muted, modifier = Modifier.padding(horizontal = 6.dp).semantics { contentDescription = description })
            }
        }
        val progress = stringResource(R.string.session_progress_description)
        Row(Modifier.padding(horizontal = SignSwipeSizes.screenPadding).padding(top = 6.dp).fillMaxWidth().height(4.dp)
            .clip(shapes.pill).background(colors.line).semantics { contentDescription = progress }) {
            if (state.done > 0) Box(Modifier.weight(state.done.toFloat()).fillMaxHeight().background(colors.ink))
            if (state.total - state.done > 0) Spacer(Modifier.weight((state.total - state.done).toFloat()))
        }
        Text(stringResource(R.string.question), style = MaterialTheme.typography.titleMedium, color = colors.ink,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp))
        state.photo?.let { photo ->
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, bottom = 24.dp)
                .cardShadow(shapes.card, colors).clip(shapes.card)) {
                SceneImage(photo, stringResource(R.string.sign_photo_description), Modifier.matchParentSize())
                Text(state.location ?: stringResource(R.string.scene_fallback_location), style = MaterialTheme.typography.labelSmall,
                    color = colors.ink, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(shapes.tag)
                        .background(colors.bg).padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
    }
}
