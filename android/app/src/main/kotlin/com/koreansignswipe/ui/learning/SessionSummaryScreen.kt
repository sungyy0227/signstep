package com.koreansignswipe.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.streak.Flame
import com.koreansignswipe.ui.streak.WeekStrip
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/**
 * SC-05 as in the prototype: the streak this session kept, this week, I know it / Review tomorrow cards and
 * the words to review; a fixed footer holds "Review N again" (this session's REVIEW cards), Back to home and
 * "Undo last swipe" (UND-03). Skipped photos are counted apart.
 */
@Composable
fun SessionSummaryScreen(
    state: LearningUiState.Summary,
    onHome: () -> Unit,
    onUndo: () -> Unit = {},
    onRetry: () -> Unit = {},
    onCancelFailure: () -> Unit = {},
    onReviewAgain: () -> Unit = {},
) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxSize()) {
        AppBar("", leading = { IconAction(SignIcons.close, stringResource(R.string.close_results), onHome) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // `.summary-head`: the streak this session kept, today's goal and the count.
            val streak = state.streak
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Flame(60.dp, strokeWidth = 1.4f)
                Text(if (streak.current > 0) pluralStringResource(R.plurals.summary_streak, streak.current, streak.current) else stringResource(R.string.summary_title),
                    style = MaterialTheme.typography.headlineMedium, color = colors.ink, textAlign = TextAlign.Center)
                val goal = if (streak.goalMet) stringResource(R.string.summary_goal_met) else stringResource(R.string.summary_goal_progress, streak.todayCount, streak.goal)
                Text(pluralStringResource(R.plurals.summary_detail, state.viewed, goal, state.viewed), style = MaterialTheme.typography.bodySmall,
                    color = colors.text2, textAlign = TextAlign.Center)
            }
            if (streak.week.isNotEmpty()) {
                WeekStrip(streak.week, Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface)
                    .padding(horizontal = 10.dp, vertical = 14.dp))
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(state.known, stringResource(R.string.stat_known), colors.knownSoft, colors.knownInk, colors.knownDeep, Modifier.weight(1f))
                Stat(state.review, stringResource(R.string.stat_review), colors.reviewSoft, colors.reviewInk, colors.reviewDeep, Modifier.weight(1f))
            }
            if (state.skipped > 0) {
                Text(stringResource(R.string.summary_skipped, state.skipped), style = MaterialTheme.typography.bodySmall, color = colors.muted,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            if (state.toReview.isNotEmpty()) {
                val description = stringResource(R.string.summary_review_list)
                Column(
                    Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(horizontal = 16.dp, vertical = 4.dp)
                        .semantics { contentDescription = description },
                ) {
                    state.toReview.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = colors.border, thickness = 1.dp)
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(item.korean, style = MaterialTheme.typography.titleMedium.copy(localeList = LocaleList("ko")), fontWeight = FontWeight.Bold,
                                color = colors.ink, modifier = Modifier.weight(1f))
                            Text(item.meaning ?: stringResource(R.string.explanation_unavailable), style = MaterialTheme.typography.labelMedium,
                                color = colors.text2, textAlign = TextAlign.End)
                        }
                    }
                }
            } else {
                Text(stringResource(R.string.summary_no_review), style = MaterialTheme.typography.bodySmall, color = colors.muted,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            if (state.failure == LearningFailure.UNDO || state.failure == LearningFailure.START) {
                ErrorNotice(stringResource(if (state.failure == LearningFailure.UNDO) R.string.error_undo else R.string.error_start)) {
                    TextAction(stringResource(R.string.retry), onRetry, enabled = !state.saving, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), onCancelFailure, enabled = !state.saving, color = colors.errorInk)
                }
            }
        }
        // `.summary-actions`: the pair of buttons, then Undo last swipe.
        Column(Modifier.fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 10.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Both buttons keep one height when a narrow screen wraps one of the labels.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.review > 0) {
                    PillButton(stringResource(R.string.review_n_again, state.review), onReviewAgain, Modifier.weight(1f).fillMaxHeight(),
                        enabled = !state.saving, review = true)
                }
                PillButton(stringResource(R.string.back_to_home), onHome, Modifier.weight(1f).fillMaxHeight(), enabled = !state.saving)
            }
            if (state.canUndo) TextAction(stringResource(R.string.undo_last_swipe), onUndo, enabled = !state.saving)
        }
    }
}

/** `.stat`: a soft card with the count above its label. */
@Composable
private fun Stat(value: Int, label: String, fill: Color, number: Color, text: Color, modifier: Modifier) {
    Column(modifier.fillMaxHeight().clip(SignSwipeTheme.shapes.notice).background(fill).padding(14.dp).semantics(mergeDescendants = true) {}) {
        Text(value.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = number)
        Text(label, style = MaterialTheme.typography.labelMedium, color = text)
    }
}
