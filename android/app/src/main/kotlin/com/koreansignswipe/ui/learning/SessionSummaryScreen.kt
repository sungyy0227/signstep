package com.koreansignswipe.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.RoundAction
import com.koreansignswipe.ui.components.RoundIcon
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.components.Tone
import com.koreansignswipe.ui.streak.Flame
import com.koreansignswipe.ui.streak.WeekStrip
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow

/**
 * SC-05. Classified count = I know it + Review again; skipped photos are counted apart.
 * "Review again" studies this session's REVIEW cards again; "Undo last swipe" brings the last photo back (UND-03).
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
        AppBar(state.header.categoryName ?: stringResource(R.string.learning_review_title),
            leading = { IconAction(SignIcons.close, stringResource(R.string.close_learning), onHome) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // `.summary-head`: the streak this session kept, today's goal and the count, then this week.
            val streak = state.streak
            Flame(60.dp, strokeWidth = 1.4f, modifier = Modifier.padding(top = 12.dp))
            Text(if (streak.current > 0) pluralStringResource(R.plurals.summary_streak, streak.current, streak.current) else stringResource(R.string.summary_title),
                style = MaterialTheme.typography.headlineMedium, color = colors.ink, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
            val goal = if (streak.goalMet) stringResource(R.string.summary_goal_met) else stringResource(R.string.summary_goal_progress, streak.todayCount, streak.goal)
            Text(pluralStringResource(R.plurals.summary_detail, state.viewed, goal, state.viewed), style = MaterialTheme.typography.bodySmall,
                color = colors.text2, textAlign = TextAlign.Center)
            if (streak.week.isNotEmpty()) {
                WeekStrip(streak.week, Modifier.padding(top = 16.dp).clip(SignSwipeTheme.shapes.card).background(colors.surface)
                    .padding(horizontal = 10.dp, vertical = 14.dp))
            }
            Row(Modifier.padding(vertical = 22.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                Ring(state.known, stringResource(R.string.ring_known), colors.known)
                Ring(state.review, stringResource(R.string.ring_review), colors.reviewInk)
            }
            if (state.skipped > 0) {
                Text(stringResource(R.string.summary_skipped, state.skipped), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            if (state.toReview.isNotEmpty()) {
                val description = stringResource(R.string.summary_review_list)
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 22.dp).cardShadow(SignSwipeTheme.shapes.card, colors, 8.dp)
                        .clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(horizontal = 18.dp, vertical = 4.dp)
                        .semantics { contentDescription = description },
                ) {
                    state.toReview.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = colors.lineSoft, thickness = 1.dp)
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(item.korean, style = MaterialTheme.typography.titleLarge.copy(localeList = LocaleList("ko")), color = colors.ink,
                                modifier = Modifier.weight(1f))
                            Text(item.meaning ?: stringResource(R.string.explanation_unavailable), style = MaterialTheme.typography.labelMedium,
                                color = colors.text2, textAlign = TextAlign.End)
                        }
                    }
                }
            } else {
                Text(stringResource(R.string.summary_no_review), style = MaterialTheme.typography.bodySmall, color = colors.muted,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 22.dp))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(SignSwipeSizes.roundGap, Alignment.CenterHorizontally)) {
                if (state.review > 0) {
                    RoundAction(stringResource(R.string.review_again_label),
                        pluralStringResource(R.plurals.review_again_description, state.review, state.review),
                        Tone.Review, enabled = !state.saving, onClick = onReviewAgain) { tint -> RoundIcon(SignIcons.repeat, tint) }
                }
                RoundAction(stringResource(R.string.home_label), stringResource(R.string.back_to_home), Tone.Ink, enabled = !state.saving, onClick = onHome) { tint ->
                    RoundIcon(SignIcons.home, tint)
                }
            }
            if (state.failure == LearningFailure.UNDO || state.failure == LearningFailure.START) {
                ErrorNotice(stringResource(if (state.failure == LearningFailure.UNDO) R.string.error_undo else R.string.error_start)) {
                    TextAction(stringResource(R.string.retry), onRetry, enabled = !state.saving, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), onCancelFailure, enabled = !state.saving, color = colors.errorInk)
                }
            }
            if (state.canUndo) TextAction(stringResource(R.string.undo_last_swipe), onUndo, enabled = !state.saving)
        }
    }
}

@Composable
private fun Ring(value: Int, label: String, tone: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(SignSwipeSizes.ring).border(3.dp, tone, SignSwipeTheme.shapes.round), contentAlignment = Alignment.Center) {
            Text(value.toString(), style = MaterialTheme.typography.displaySmall, color = tone)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = tone)
    }
}
