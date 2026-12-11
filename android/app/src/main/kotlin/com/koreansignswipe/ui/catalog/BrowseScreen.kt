package com.koreansignswipe.ui.catalog

import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.ui.guidance.FeatureGuideTrigger

import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.ReplaceSessionDialog
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** SC-03 All signs: category chips, then each set of 10 with its Korean words, status dots and Start this set. */
@Composable
fun BrowseScreen(categoryId: CategoryId?, viewModel: BrowseViewModel = hiltViewModel()) {
    FeatureGuideTrigger(FeatureGuide.BROWSE)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(categoryId) { viewModel.open(categoryId) }
    PolicyBackHandler(AppNavigationState(Route.Browse(categoryId), saving = state.busy)) { if (it == BackDecision.Home) viewModel.back() }
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(R.string.all_signs_title), leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), viewModel::back) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding).padding(top = 8.dp, bottom = 22.dp)) {
            // `.chips` wraps: every category stays readable on a narrow screen.
            FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.categories.forEach { chip -> Chip(chip.name, chip.id == state.selected) { viewModel.select(chip.id) } }
            }
            if (state.readFailure) ErrorNotice(stringResource(R.string.read_error))
            state.sets.forEach { set -> SetCard(set, enabled = !state.busy && !state.readFailure) { viewModel.startSet(set.index) } }
            if (state.startFailed) {
                ErrorNotice(stringResource(R.string.error_start)) {
                    TextAction(stringResource(R.string.retry), viewModel::retryStart, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), viewModel::dismissStartError, color = colors.errorInk)
                }
            }
        }
    }
    if (state.replacePrompt) {
        ReplaceSessionDialog(onContinue = viewModel::continueSession, onStartNew = viewModel::confirmReplace,
            onCancel = viewModel::cancelReplace, busy = state.busy)
    }
}

/** `.chip`: grey pill, near-black when selected. */
@Composable
fun Chip(text: String, active: Boolean, onClick: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Box(
        Modifier.heightIn(min = 40.dp).clip(SignSwipeTheme.shapes.pill).background(if (active) colors.accent else colors.surface)
            .clickable(role = Role.Button, onClick = onClick).semantics { selected = active }.padding(horizontal = SignSwipeSizes.chipPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (active) colors.raised else colors.ink, maxLines = 1)
    }
}

/** `.set-card`: Set n, its words in a white two-column list with status dots, the legend and Start this set. */
@Composable
private fun SetCard(set: BrowseSet, enabled: Boolean, onStart: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.set_title, set.index + 1), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, color = colors.ink, modifier = Modifier.weight(1f))
            Text(pluralStringResource(R.plurals.set_detail, set.words.size, set.words.size), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        // `.word-grid`: rows of two `.word-cell`s, each underlined by a hairline.
        Column(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.notice).background(colors.raised).padding(horizontal = 14.dp, vertical = 4.dp)) {
            set.words.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { WordCellView(it, Modifier.weight(1f)) }
                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(colors.known, null, stringResource(R.string.legend_known))
            Legend(colors.review, null, stringResource(R.string.legend_review))
            Legend(null, colors.faint, stringResource(R.string.legend_new))
        }
        PillButton(stringResource(R.string.start_set), onStart, enabled = enabled)
    }
}

@Composable
private fun WordCellView(word: WordCell, modifier: Modifier) {
    val colors = SignSwipeTheme.colors
    val status = stringResource(when (word.status) {
        WordStatus.KNOWN -> R.string.legend_known
        WordStatus.REVIEW -> R.string.status_review_again
        WordStatus.NEW -> R.string.legend_new
    })
    val description = "${word.korean}, $status"
    Row(
        modifier.heightIn(min = 44.dp).drawBehind {
            val line = 1.dp.toPx()
            drawRect(colors.line, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
        }.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(word.korean, style = MaterialTheme.typography.titleMedium.copy(localeList = LocaleList("ko")), fontWeight = FontWeight.Bold,
            color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        when (word.status) {
            WordStatus.KNOWN -> Dot(colors.known, null)
            WordStatus.REVIEW -> Dot(colors.review, null)
            WordStatus.NEW -> Dot(null, colors.faint)
        }
    }
}

@Composable
private fun Dot(fill: Color?, ring: Color?) {
    Box(Modifier.size(9.dp).clip(SignSwipeTheme.shapes.round)
        .then(if (fill != null) Modifier.background(fill) else Modifier)
        .then(if (ring != null) Modifier.border(1.5.dp, ring, SignSwipeTheme.shapes.round) else Modifier))
}

@Composable
private fun Legend(fill: Color?, ring: Color?, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Dot(fill, ring)
        Text(label, style = MaterialTheme.typography.bodySmall, color = SignSwipeTheme.colors.text2)
    }
}
