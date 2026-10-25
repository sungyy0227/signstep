package com.koreansignswipe.ui.catalog

import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.AppTab
import com.koreansignswipe.ui.components.BottomTabs
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.LevelDots
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.StageChip
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** SC-06 My words: filter tabs, the studied words newest first, or an empty state. */
@Composable
fun RecordsScreen(onTab: (AppTab) -> Unit, viewModel: RecordsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    PolicyBackHandler(AppNavigationState(Route.Records)) { if (it == BackDecision.Home) onTab(AppTab.LEARN) }
    Column(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.records_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
            color = colors.ink, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp))
        val filtersDescription = stringResource(R.string.filters_description)
        Row(Modifier.fillMaxWidth().padding(horizontal = SignSwipeSizes.screenPadding, vertical = 6.dp).semantics { contentDescription = filtersDescription },
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.filter_all, state.counts.all), state.filter == RecordFilter.ALL) { viewModel.setFilter(RecordFilter.ALL) }
            Chip(stringResource(R.string.filter_review, state.counts.toReview), state.filter == RecordFilter.REVIEW) { viewModel.setFilter(RecordFilter.REVIEW) }
            Chip(stringResource(R.string.filter_known, state.counts.known), state.filter == RecordFilter.KNOWN) { viewModel.setFilter(RecordFilter.KNOWN) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> Unit
                state.readFailure -> ErrorNotice(stringResource(R.string.read_error), Modifier.padding(horizontal = SignSwipeSizes.screenPadding))
                state.empty != null -> Empty(state.empty!!, onShowAll = viewModel::showAll, onStart = viewModel::startLearning)
                else -> WordList(state, viewModel)
            }
        }
        BottomTabs(AppTab.RECORDS, onTab)
    }
}

@Composable
private fun WordList(state: RecordsUiState, viewModel: RecordsViewModel) {
    // The list remembers where it was, through the ViewModel, so Back from a detail returns here.
    val list = rememberLazyListState(state.scroll.first, state.scroll.second)
    LaunchedEffect(state.filter) { if (state.scroll == (0 to 0)) list.scrollToItem(0) }
    DisposableEffect(list) { onDispose { viewModel.saveScroll(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) } }
    LazyColumn(state = list, contentPadding = PaddingValues(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 8.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(state.rows, key = { it.cardId.value }) { row -> WordCard(row) { viewModel.openDetail(row.cardId) } }
    }
}

/** `.word-card`: stage chip, Korean, level dots and "category · due". */
@Composable
private fun WordCard(row: RecordRow, onClick: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StageChip(row.stage, row.known)
        Text(row.korean, style = MaterialTheme.typography.headlineSmall.copy(localeList = LocaleList("ko")), color = colors.ink)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LevelDots(row.level)
            Text(stringResource(R.string.record_row, row.categoryName, dueText(row.due)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

@Composable
fun dueText(due: DueLabel): String = when (due) {
    DueLabel.Now -> stringResource(R.string.due_now)
    is DueLabel.Hours -> pluralStringResource(R.plurals.due_hours, due.hours, due.hours)
    is DueLabel.Days -> pluralStringResource(R.plurals.due_days, due.days, due.days)
}

@Composable
private fun Empty(kind: RecordsEmpty, onShowAll: () -> Unit, onStart: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val nothing = kind == RecordsEmpty.NOTHING_YET
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(56.dp).clip(SignSwipeTheme.shapes.round).background(colors.surface), contentAlignment = Alignment.Center) {
            Icon(SignIcons.book, contentDescription = null, tint = colors.muted, modifier = Modifier.size(24.dp))
        }
        Text(stringResource(if (nothing) R.string.records_empty_title else R.string.records_filter_empty_title),
            style = MaterialTheme.typography.titleMedium, color = colors.ink, textAlign = TextAlign.Center)
        Text(stringResource(if (nothing) R.string.records_empty_body else R.string.records_filter_empty_body),
            style = MaterialTheme.typography.bodySmall, color = colors.muted, textAlign = TextAlign.Center)
        PillButton(stringResource(if (nothing) R.string.start_learning else R.string.show_all), if (nothing) onStart else onShowAll,
            modifier = Modifier.padding(top = 10.dp).heightIn(min = 48.dp))
    }
}
