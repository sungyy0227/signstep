package com.koreansignswipe.ui.streak

import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.ui.guidance.FeatureGuideTrigger

import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import java.time.format.TextStyle

/** SC-10: hero, best streak and this month's days/choices, the month calendar with month steps, and how a day counts. */
@Composable
fun StreakScreen(viewModel: StreakViewModel = hiltViewModel()) {
    FeatureGuideTrigger(FeatureGuide.CALENDAR)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PolicyBackHandler(AppNavigationState(Route.Streak)) { if (it == BackDecision.Home) viewModel.back() }
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(R.string.streak_title), leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), viewModel::back) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding).padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (state.readFailure) ErrorNotice(stringResource(R.string.read_error)) else StreakContent(state, viewModel)
        }
    }
}

@Composable
private fun StreakContent(state: StreakUiState, viewModel: StreakViewModel) {
    val colors = SignSwipeTheme.colors
    val summary = state.summary
    Row(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.streakBg).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Flame(52.dp, strokeWidth = 1.5f)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(pluralStringResource(R.plurals.streak_hero_days, summary.current, summary.current),
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp), fontWeight = FontWeight.ExtraBold, color = colors.ink)
            Text(when (state.message) {
                StreakMessage.START -> stringResource(R.string.streak_message_start)
                StreakMessage.KEEP_GOING -> stringResource(R.string.streak_message_keep)
                StreakMessage.TOMORROW -> stringResource(R.string.streak_message_tomorrow, summary.current + 1)
            }, style = MaterialTheme.typography.bodySmall, color = colors.streakInk)
        }
    }
    // The screen's own configuration follows the app language on every Android version.
    val locale = LocalConfiguration.current.locales[0]
    val shortMonth = state.month.month.getDisplayName(TextStyle.SHORT, locale)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat(summary.best.toString(), stringResource(R.string.stat_best), Modifier.weight(1f))
        Stat(state.studiedDays.toString(), stringResource(R.string.stat_days_in, shortMonth), Modifier.weight(1f))
        Stat(state.signs.toString(), stringResource(R.string.stat_signs_in, shortMonth), Modifier.weight(1f))
    }
    val monthName = stringResource(R.string.calendar_month, state.month.month.getDisplayName(TextStyle.FULL, locale), state.month.year)
    Column(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)
        .semantics { contentDescription = monthName }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconAction(SignIcons.back, stringResource(R.string.previous_month), viewModel::previousMonth, enabled = state.canPrevious)
            Text(monthName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.ink,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconAction(SignIcons.chev, stringResource(R.string.next_month), viewModel::nextMonth, enabled = state.canNext)
        }
        MonthCalendar(state.days, summary.goal, Modifier.padding(top = 6.dp))
        CalendarLegend(summary.goal)
    }
    Text(stringResource(R.string.streak_note), style = MaterialTheme.typography.bodySmall, color = colors.muted)
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    val colors = SignSwipeTheme.colors
    Column(modifier.clip(SignSwipeTheme.shapes.notice).background(colors.surface).padding(14.dp).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = colors.ink)
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}
