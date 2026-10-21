package com.koreansignswipe.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow

/** The example is the first catalog card, as in the prototype. */
private val ExamplePhoto = AssetId("g01")

/** SC-01: first run (Start saves completion) or "How swiping works" replay (Done saves nothing). */
@Composable
fun OnboardingScreen(replay: Boolean, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The example takes the height left by the text, guide and button, within 200..420dp (`flex: 1`).
        val photoHeight = (maxHeight - ReservedHeight).coerceIn(SignSwipeSizes.examplePhotoMin, SignSwipeSizes.examplePhotoMax)
        OnboardingContent(replay, state, viewModel, photoHeight)
    }
}

@Composable
private fun OnboardingContent(replay: Boolean, state: OnboardingUiState, viewModel: OnboardingViewModel, photoHeight: Dp) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 28.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.intro_brand), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                Text(stringResource(R.string.intro_title), style = MaterialTheme.typography.headlineMedium, color = colors.ink,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                Text(stringResource(R.string.intro_subtitle), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            }
            ExampleCard(photoHeight)
            Row(
                Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(40.dp, Alignment.CenterHorizontally),
            ) {
                Guide(SignIcons.back, colors.review, stringResource(R.string.guide_review_title), stringResource(R.string.guide_review_body))
                Guide(SignIcons.check, colors.known, stringResource(R.string.guide_known_title), stringResource(R.string.guide_known_body))
            }
            if (state.saveFailed) {
                ErrorNotice(stringResource(R.string.error_onboarding_save)) {
                    TextAction(stringResource(R.string.retry), { viewModel.done(replay) }, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), viewModel::dismissError, color = colors.errorInk)
                }
            }
        }
        PillButton(
            stringResource(if (replay) R.string.intro_done else R.string.intro_start),
            onClick = { viewModel.done(replay) }, enabled = !state.busy,
            modifier = Modifier.padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 16.dp, bottom = 18.dp),
        )
    }
}

@Composable
private fun ExampleCard(height: Dp) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Box(Modifier.fillMaxWidth().padding(top = 24.dp).height(height)) {
        // The faint card behind the example, as in `.intro-card::before`.
        Box(Modifier.matchParentSize().padding(start = 14.dp, end = 14.dp, top = 16.dp).scale(0.96f).alpha(0.6f)
            .clip(shapes.card).background(colors.back))
        Box(Modifier.matchParentSize().padding(bottom = 8.dp).cardShadow(shapes.card, colors).clip(shapes.card)) {
            SceneImage(ExamplePhoto, stringResource(R.string.intro_photo_description), Modifier.matchParentSize())
            Text(stringResource(R.string.intro_example), style = MaterialTheme.typography.labelSmall, color = colors.ink,
                modifier = Modifier.padding(14.dp).clip(shapes.tag).background(colors.bg).padding(horizontal = 10.dp, vertical = 5.dp))
        }
    }
}

/** Heading, guide row, footer button and their spacing, as laid out in the prototype. */
private val ReservedHeight = 430.dp

@Composable
private fun Guide(icon: ImageVector, tone: Color, title: String, body: String) {
    Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(SignSwipeSizes.guideIcon).border(2.dp, tone, SignSwipeTheme.shapes.round), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.size(SignSwipeSizes.icon))
        }
        Text(title, style = MaterialTheme.typography.labelMedium, color = tone)
        Text(body, style = MaterialTheme.typography.bodySmall, color = SignSwipeTheme.colors.muted, textAlign = TextAlign.Center)
    }
}
