package com.koreansignswipe.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.InfoNotice
import com.koreansignswipe.ui.components.Meter
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.ProgressBar
import com.koreansignswipe.ui.components.RoundAction
import com.koreansignswipe.ui.components.RoundIcon
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.components.Tone
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow
import kotlinx.coroutines.launch

/**
 * SC-02. Review, Browse all signs and My signs are shown as in the prototype but stay disabled:
 * their flows belong to Phases 8 and 9.
 */
@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(R.string.home_title)) {
            IconAction(SignIcons.settings, stringResource(R.string.settings_description), viewModel::openSettings)
        }
        // Side padding is per element: the carousel runs edge to edge so card shadows have room (`margin: 0 -20px`).
        val side = Modifier.padding(horizontal = SignSwipeSizes.screenPadding)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 22.dp)) {
            if (state.readFailure) {
                ErrorNotice(stringResource(R.string.read_error), side) {
                    TextAction(stringResource(R.string.try_again), viewModel::retryRead, color = colors.errorInk)
                }
            } else {
                Column(side.padding(top = 4.dp)) {
                    ProgressBar(state.learned, state.toReview, state.learned + state.toReview + state.fresh,
                        stringResource(R.string.home_progress_description, state.learned, state.toReview, state.fresh))
                    Text(stringResource(R.string.home_progress, state.learned, state.toReview, state.fresh),
                        style = MaterialTheme.typography.bodySmall, color = colors.muted, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
            state.active?.let { active -> ContinueBanner(active, enabled = !state.readFailure, onContinue = viewModel::continueSession, modifier = side) }
            Text(stringResource(R.string.pick_place), style = MaterialTheme.typography.titleMedium, color = colors.ink,
                textAlign = TextAlign.Center, modifier = side.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp))
            CategoryPicker(state, onStart = viewModel::start, sidePadding = SignSwipeSizes.screenPadding)
            if (state.startFailed) {
                ErrorNotice(stringResource(R.string.error_start), side) {
                    TextAction(stringResource(R.string.retry), viewModel::retryStart, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), viewModel::dismissStartError, color = colors.errorInk)
                }
            }
        }
        Tabs()
    }
    if (state.replacePrompt) {
        ReplaceSessionDialog(
            onContinue = viewModel::continueSession,
            onStartNew = viewModel::confirmReplace,
            onCancel = viewModel::cancelReplace,
            busy = state.busy,
        )
    }
}

@Composable
private fun ContinueBanner(active: ActiveSession, enabled: Boolean, onContinue: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Row(
        modifier.fillMaxWidth().padding(top = 14.dp).cardShadow(shapes.banner, colors, 8.dp).clip(shapes.banner)
            .background(colors.surface).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.continue_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = colors.ink)
            Text(stringResource(R.string.continue_detail, active.categoryName ?: stringResource(R.string.learning_review_title), active.done, active.total),
                style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        Row(
            Modifier.heightIn(min = 42.dp).clip(shapes.pill).background(colors.ink)
                .clickable(enabled = enabled, role = Role.Button, onClick = onContinue).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.continue_action), style = MaterialTheme.typography.labelMedium, color = colors.bg)
            Icon(SignIcons.arrow, contentDescription = null, tint = colors.bg, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun CategoryPicker(state: HomeUiState, onStart: (CategoryId) -> Unit, sidePadding: Dp) {
    val side = Modifier.padding(horizontal = sidePadding)
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    val tiles = state.categories
    if (tiles.isEmpty()) return
    val pager = rememberPagerState { tiles.size }
    val scope = rememberCoroutineScope()
    val description = stringResource(R.string.categories_description)
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val photoHeight = (windowHeight * SignSwipeSizes.CATEGORY_PHOTO_SCREEN_SHARE)
        .coerceIn(SignSwipeSizes.categoryPhotoMin, SignSwipeSizes.categoryPhotoMax)
    HorizontalPager(
        pager,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }.testTag("category-pager"),
    ) { page ->
        val tile = tiles[page]
        Column(
            side.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp).cardShadow(shapes.card, colors).clip(shapes.card)
                .background(colors.surface).semantics { contentDescription = tile.name },
        ) {
            SceneImage(tile.photo, null, Modifier.fillMaxWidth().height(photoHeight))
            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(tile.name, style = MaterialTheme.typography.titleLarge, color = colors.ink, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.carousel_position, page + 1, tiles.size), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
                Meter(if (state.readFailure) 0 else tile.learned, tile.total)
                Text(
                    if (state.readFailure) stringResource(R.string.category_meter_unavailable, tile.total)
                    else stringResource(R.string.category_meter, tile.learned, tile.total, tile.ready),
                    style = MaterialTheme.typography.bodySmall, color = colors.muted,
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.Center) {
        tiles.forEachIndexed { index, tile ->
            val current = pager.currentPage == index
            val label = stringResource(R.string.show_category, tile.name)
            Box(
                Modifier.size(SignSwipeSizes.minTouch).clickable(role = Role.Button) { scope.launch { pager.animateScrollToPage(index) } }
                    .semantics { contentDescription = label; selected = current },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.height(8.dp).width(if (current) 20.dp else 8.dp).clip(shapes.pill).background(if (current) colors.ink else colors.border))
            }
        }
    }
    val selected = tiles[pager.currentPage.coerceIn(tiles.indices)]
    if (state.emptyCategory == selected.id) {
        InfoNotice(stringResource(R.string.empty_category, selected.name), side) {
            TextAction(stringResource(R.string.browse_this_category), {}, enabled = false, color = colors.knownInk, underline = true)
        }
    }
    Row(side.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(SignSwipeSizes.roundGap, Alignment.CenterHorizontally)) {
        RoundAction(
            label = stringResource(R.string.review_label),
            description = pluralStringResource(R.plurals.review_description, state.toReview, state.toReview),
            tone = Tone.Review, enabled = false, onClick = {},
        ) { tint ->
            Text(if (state.readFailure) stringResource(R.string.unavailable_count) else state.toReview.toString(),
                style = MaterialTheme.typography.headlineMedium, color = tint)
        }
        RoundAction(
            label = stringResource(R.string.start_label),
            description = stringResource(R.string.start_description, selected.name),
            tone = Tone.Known, enabled = !state.readFailure && !state.busy, onClick = { onStart(selected.id) },
        ) { tint -> RoundIcon(SignIcons.play, tint) }
    }
    TextAction(stringResource(R.string.browse_all), {}, enabled = false,
        modifier = side.fillMaxWidth().padding(top = 10.dp))
}

@Composable
private fun Tabs() {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.tabs_description)
    Column(Modifier.fillMaxWidth().background(colors.bg).semantics { contentDescription = description }) {
        HorizontalDivider(color = colors.line, thickness = 1.dp)
        Row(Modifier.fillMaxWidth().height(SignSwipeSizes.tabBar)) {
            Tab(stringResource(R.string.tab_learn), active = true, enabled = true)
            Tab(stringResource(R.string.tab_records), active = false, enabled = false)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(text: String, active: Boolean, enabled: Boolean) {
    val colors = SignSwipeTheme.colors
    Box(
        Modifier.weight(1f).fillMaxSize().clickable(enabled = enabled && !active, role = Role.Tab) {}
            .semantics { selected = active },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) colors.ink else colors.muted.copy(alpha = if (enabled) 1f else 0.6f))
    }
}

/** DG-02: keep the active session, replace it (records stay), or cancel. */
@Composable
private fun ReplaceSessionDialog(onContinue: () -> Unit, onStartNew: () -> Unit, onCancel: () -> Unit, busy: Boolean) {
    val colors = SignSwipeTheme.colors
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.width(340.dp).clip(SignSwipeTheme.shapes.card).background(colors.bg).padding(24.dp),
        ) {
            Text(stringResource(R.string.replace_title), style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.replace_body), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.replace_continue), onContinue, enabled = !busy)
                PillButton(stringResource(R.string.replace_new), onStartNew, enabled = !busy, secondary = true)
                TextAction(stringResource(R.string.cancel), onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
