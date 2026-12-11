package com.koreansignswipe.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** The example is the first catalog card, as in the prototype. */
private val ExamplePhoto = AssetId("g01")

/** Heading, guide cards, footer button and their spacing, as laid out in the prototype. */
private val ReservedHeight = 390.dp

/** SC-01 (confirmed design): first run (Start saves completion) or "How swiping works" replay (Done saves nothing). */
@Composable
fun OnboardingScreen(replay: Boolean, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // The replay returns to Settings; the first guide keeps the system default and is not marked done.
    PolicyBackHandler(AppNavigationState(Route.Onboarding(replay), saving = state.busy)) {
        if (it == BackDecision.Settings) viewModel.done(replay = true)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The example takes the height left by the text, guides and button (`flex: 1; min-height: 180px`).
        val photoHeight = (maxHeight - ReservedHeight).coerceIn(SignSwipeSizes.examplePhotoMin, SignSwipeSizes.examplePhotoMax)
        OnboardingContent(replay, state, viewModel, photoHeight)
    }
}

@Composable
private fun OnboardingContent(replay: Boolean, state: OnboardingUiState, viewModel: OnboardingViewModel, photoHeight: Dp) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.signstep_mark), contentDescription = null,
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)))
                Text(stringResource(R.string.brand_name), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
            Text(stringResource(R.string.intro_title), style = MaterialTheme.typography.headlineMedium, color = colors.ink,
                modifier = Modifier.padding(top = 16.dp, bottom = 10.dp))
            Text(stringResource(R.string.intro_subtitle), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            Box(Modifier.fillMaxWidth().padding(top = 20.dp).height(photoHeight).clip(shapes.card).background(colors.surface)) {
                SceneImage(ExamplePhoto, stringResource(R.string.intro_photo_description), Modifier.matchParentSize())
                Text(stringResource(R.string.intro_example), style = MaterialTheme.typography.labelSmall, color = colors.ink,
                    modifier = Modifier.padding(12.dp).clip(shapes.tag).background(colors.raised).padding(horizontal = 9.dp, vertical = 4.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Guide(SignIcons.closeBold, colors.reviewSoft, colors.review,
                    stringResource(R.string.guide_review_title), stringResource(R.string.guide_review_body))
                Guide(SignIcons.checkBold, colors.known, colors.raised,
                    stringResource(R.string.guide_known_title), stringResource(R.string.guide_known_body))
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

/** `.guide`: a grey card with a round icon, a title and one line of help. */
@Composable
private fun RowScope.Guide(icon: ImageVector, disc: Color, tint: Color, title: String, body: String) {
    val colors = SignSwipeTheme.colors
    Row(
        Modifier.weight(1f).clip(SignSwipeTheme.shapes.notice).background(colors.surface).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(SignSwipeSizes.guideIcon).clip(SignSwipeTheme.shapes.round).background(disc), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.ink)
            Text(body, style = MaterialTheme.typography.bodySmall, color = colors.text2)
        }
    }
}
