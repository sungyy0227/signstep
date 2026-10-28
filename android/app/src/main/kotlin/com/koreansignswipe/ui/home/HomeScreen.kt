package com.koreansignswipe.ui.home

import androidx.compose.ui.text.style.TextAlign
import com.koreansignswipe.ui.components.IconBadge
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import android.text.Annotation
import android.text.Spanned
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.StreakSummary
import com.koreansignswipe.ui.components.AppTab
import com.koreansignswipe.ui.components.BottomTabs
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.InfoNotice
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.ReplaceSessionDialog
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.navigation.ResetDialog
import com.koreansignswipe.ui.streak.Flame
import com.koreansignswipe.ui.streak.WeekStrip
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import java.time.LocalTime

/**
 * SC-02 (confirmed design): greeting, the streak card (week and today's goal, opens SC-10), Continue
 * learning or Start learning with category chips, then Review, All signs and Quiz. The ready counts are
 * recounted on resume, since the device may have slept past a due time.
 */
@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    Column(Modifier.fillMaxSize().testTag("home")) {
        Row(Modifier.fillMaxWidth().heightIn(min = SignSwipeSizes.appBar).padding(start = 20.dp, end = 20.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // The decorative mark (aria-hidden in the prototype) grows with large text instead of spilling out.
            Box(Modifier.sizeIn(minWidth = 30.dp, minHeight = 30.dp).clip(SignSwipeTheme.shapes.round).background(colors.accentSoft)
                .padding(3.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.brand_mark), style = MaterialTheme.typography.titleSmall.copy(localeList = LocaleList("ko")), fontWeight = FontWeight.SemiBold, color = colors.accentInk)
            }
            Text(stringResource(R.string.brand_name), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.muted)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding).padding(top = 8.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Greeting()
            if (state.readFailure) {
                ErrorNotice(stringResource(R.string.read_error)) {
                    TextAction(stringResource(R.string.try_again), viewModel::retryRead, color = colors.errorInk)
                    TextAction(stringResource(R.string.reset_confirm), viewModel::requestReset, color = colors.errorInk)
                }
                Text(stringResource(R.string.read_error_body), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                if (state.resetFailed) ErrorNotice(stringResource(R.string.error_reset))
            } else if (!state.loading) {
                StreakCard(state.streak, viewModel::openStreak)
            }
            if (!state.loading) LearnCard(state, viewModel)
            state.emptyCategory?.let { empty ->
                val name = state.categories.firstOrNull { it.id == empty }?.name ?: empty.value
                InfoNotice(stringResource(R.string.empty_category, name)) {
                    TextAction(stringResource(R.string.browse_this_category), { viewModel.browse(empty) }, color = colors.accentInk, underline = true)
                }
            }
            if (state.startFailed) {
                ErrorNotice(stringResource(R.string.error_start)) {
                    TextAction(stringResource(R.string.retry), viewModel::retryStart, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), viewModel::dismissStartError, color = colors.errorInk)
                }
            }
            // The quiz is the other way to study, so it sits right under the learn card, full width; the four
            // half tiles below then pair up evenly.
            QuizTile(enabled = !state.loading && !state.readFailure, onClick = viewModel::openQuiz)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Always tappable: with nothing to review, the tap opens an empty state instead of a dimmed tile.
                val reviewEnabled = !state.readFailure && !state.busy
                Tile(
                    icon = SignIcons.repeat, iconTint = colors.reviewHue.ink, iconBackground = colors.reviewHue.soft,
                    title = if (state.readFailure) stringResource(R.string.review_tile_unavailable) else stringResource(R.string.review_tile, state.toReview),
                    detail = stringResource(if (state.toReview == 0 && !state.readFailure) R.string.review_tile_none else R.string.review_tile_detail),
                    description = pluralStringResource(R.plurals.review_description, state.toReview, state.toReview),
                    enabled = reviewEnabled, onClick = viewModel::startReview,
                )
                Tile(
                    icon = SignIcons.book, iconTint = colors.browseHue.ink, iconBackground = colors.browseHue.soft,
                    title = stringResource(R.string.all_signs_title),
                    detail = stringResource(R.string.all_signs_detail, state.categories.size, state.categories.sumOf { it.total }),
                    description = stringResource(R.string.all_signs_title),
                    enabled = !state.loading, onClick = { viewModel.browse(null) },
                )
            }
            // The camera features sit in the same half tiles as review and all signs, each in its own hue.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(
                    icon = SignIcons.camera, iconTint = colors.interpretHue.ink, iconBackground = colors.interpretHue.soft,
                    title = stringResource(R.string.interpret_entry),
                    detail = stringResource(R.string.interpret_tile_detail),
                    description = stringResource(R.string.interpret_entry),
                    enabled = true, onClick = viewModel::openInterpret, modifier = Modifier.testTag("interpret-entry"),
                )
                Tile(
                    icon = SignIcons.flag, iconTint = colors.missionHue.ink, iconBackground = colors.missionHue.soft,
                    title = stringResource(R.string.mission_title),
                    detail = stringResource(R.string.mission_tile_detail),
                    description = stringResource(R.string.mission_title),
                    enabled = !state.loading && !state.readFailure, onClick = viewModel::openMissions,
                )
            }
        }
        BottomTabs(AppTab.LEARN, viewModel::openTab)
    }
    if (state.confirmReset) ResetDialog(busy = state.busy, onConfirm = viewModel::confirmReset, onCancel = viewModel::cancelReset)
    if (state.reviewEmpty)
        AlertDialog(
            onDismissRequest = viewModel::dismissReviewEmpty,
            icon = { IconBadge(SignIcons.checkCircle, SignSwipeTheme.colors.reviewHue, 44.dp) },
            title = { Text(stringResource(R.string.review_empty_title), textAlign = TextAlign.Center) },
            text = { Text(stringResource(R.string.review_empty_body), textAlign = TextAlign.Center) },
            confirmButton = { TextButton(onClick = viewModel::quizFromReviewEmpty) { Text(stringResource(R.string.review_empty_quiz)) } },
            dismissButton = { TextButton(onClick = viewModel::dismissReviewEmpty) { Text(stringResource(R.string.review_empty_close)) } },
        )
    if (state.replacePrompt) {
        ReplaceSessionDialog(
            onContinue = viewModel::continueSession,
            onStartNew = viewModel::confirmReplace,
            onCancel = viewModel::cancelReplace,
            busy = state.busy,
        )
    }
}

/**
 * `.greeting`: one whole sentence per time of day (no pieces glued together, AP-05); the part marked
 * `<annotation type="accent">` in the resource is drawn in light blue.
 */
@Composable
private fun Greeting() {
    val colors = SignSwipeTheme.colors
    val hour = LocalTime.now().hour
    val id = when {
        hour < 12 -> R.string.greeting_morning
        hour < 18 -> R.string.greeting_afternoon
        else -> R.string.greeting_evening
    }
    val text = LocalContext.current.resources.getText(id)
    Text(buildAnnotatedString {
        append(text.toString())
        (text as? Spanned)?.getSpans(0, text.length, Annotation::class.java)?.filter { it.key == "type" && it.value == "accent" }?.forEach {
            addStyle(SpanStyle(color = colors.accentText), text.getSpanStart(it), text.getSpanEnd(it))
        }
    }, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp, letterSpacing = (-0.3).sp), fontWeight = FontWeight.SemiBold,
        color = colors.ink, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
}

/** `.streak-card`: flame, N-day streak, Best, the week and today's goal with its meter. Opens SC-10. */
@Composable
private fun StreakCard(streak: StreakSummary, onOpen: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.streak_card_description, streak.current)
    Column(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface)
            .clickable(role = Role.Button, onClick = onOpen).semantics { contentDescription = description }
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Flame(22.dp)
            // With large text, Best moves under the title instead of being squeezed beside it.
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (streak.current > 0) pluralStringResource(R.plurals.streak_days, streak.current, streak.current) else stringResource(R.string.streak_start),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.ink, modifier = Modifier.alignByBaseline())
                Text(stringResource(R.string.best_streak, streak.best), style = MaterialTheme.typography.bodySmall, color = colors.muted,
                    maxLines = 1, modifier = Modifier.alignByBaseline())
            }
            Icon(SignIcons.chev, contentDescription = null, tint = colors.muted, modifier = Modifier.size(16.dp))
        }
        WeekStrip(streak.week)
        HorizontalDivider(color = Color(0xFFE3E6EA), thickness = 1.dp)
        Row(Modifier.fillMaxWidth()) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(stringResource(R.string.today_label)) }
                append(" ")
                append(stringResource(R.string.today_words, streak.todayCount, streak.goal))
            }, style = MaterialTheme.typography.bodySmall, color = colors.ink, modifier = Modifier.weight(1f))
            Text(if (streak.goalMet) stringResource(R.string.goal_met) else stringResource(R.string.to_go, streak.toGo),
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.accentInk)
        }
        Row(Modifier.fillMaxWidth().height(7.dp).clip(SignSwipeTheme.shapes.pill).background(Color(0xFFE2E6EB))) {
            val done = streak.todayCount.coerceAtMost(streak.goal)
            if (done > 0) Box(Modifier.weight(done.toFloat()).height(7.dp).clip(SignSwipeTheme.shapes.pill).background(colors.accentMid))
            if (streak.goal - done > 0) Box(Modifier.weight((streak.goal - done).toFloat()))
        }
    }
}

/** `.learn-card`: Continue learning for the active session, or Start learning with the category chips. */
@Composable
private fun LearnCard(state: HomeUiState, viewModel: HomeViewModel) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.card
    val active = state.active
    if (active != null) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 88.dp).learnCardShadow(shape).clip(shape).background(colors.accentCard)
                .clickable(enabled = !state.readFailure, role = Role.Button, onClick = viewModel::continueSession)
                .padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PlayDisc()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.continue_learning), style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    fontWeight = FontWeight.SemiBold, color = colors.accentCardInk)
                Text(stringResource(R.string.continue_word, active.categoryName ?: stringResource(R.string.learning_review_title),
                    (active.done + 1).coerceAtMost(active.total), active.total), style = MaterialTheme.typography.bodySmall, color = colors.accentCardText)
            }
            active.nextPhoto?.let { NextSignThumb(it) }
        }
    } else if (state.categories.isNotEmpty()) {
        StartLearning(state, viewModel)
    }
}

@Composable
private fun StartLearning(state: HomeUiState, viewModel: HomeViewModel) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.card
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val chosen = state.categories[selectedIndex.coerceIn(state.categories.indices)]
    Column(Modifier.fillMaxWidth().learnCardShadow(shape).clip(shape).background(colors.accentCard).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PlayDisc()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.start_learning), style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    fontWeight = FontWeight.SemiBold, color = colors.accentCardInk)
                Text(stringResource(R.string.start_learning_detail), style = MaterialTheme.typography.bodySmall, color = colors.accentCardText)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.categories.forEachIndexed { index, tile ->
                val isSelected = tile.id == chosen.id
                val label = stringResource(R.string.show_category, tile.name)
                Row(
                    Modifier.heightIn(min = 40.dp).clip(SignSwipeTheme.shapes.pill).background(if (isSelected) colors.navy else colors.raised)
                        .clickable(role = Role.Button) { selectedIndex = index }
                        .semantics(mergeDescendants = true) { contentDescription = label; selected = isSelected }
                        .padding(horizontal = SignSwipeSizes.chipPadding),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val tint = if (isSelected) colors.raised else colors.ink
                    Text(tile.name, style = MaterialTheme.typography.labelMedium, color = tint)
                    Text(if (state.readFailure) "—" else tile.ready.toString(), style = MaterialTheme.typography.labelMedium, color = tint.copy(alpha = 0.7f))
                }
            }
        }
        val startLabel = stringResource(R.string.start_category, chosen.name)
        PillButton(startLabel, { viewModel.start(chosen.id) }, enabled = !state.readFailure && !state.busy,
            modifier = Modifier.padding(horizontal = 18.dp).semantics { contentDescription = startLabel })
    }
}

/** Navy is used only here, so Continue learning is the one thing that stands out on home. */
@Composable
private fun PlayDisc() {
    val colors = SignSwipeTheme.colors
    val round = SignSwipeTheme.shapes.round
    Box(Modifier.size(52.dp).shadow(8.dp, round, clip = false, ambientColor = colors.navy.copy(alpha = 0.30f), spotColor = colors.navy.copy(alpha = 0.30f))
        .clip(round).background(colors.navy), contentAlignment = Alignment.Center) {
        Icon(SignIcons.play, contentDescription = null, tint = colors.raised, modifier = Modifier.size(20.dp))
    }
}

/** `.learn-thumb`: the sign Continue learning opens on, with a white ring and a soft shade at the bottom. */
@Composable
private fun NextSignThumb(photo: AssetId) {
    val colors = SignSwipeTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.size(68.dp).shadow(6.dp, shape, clip = false, ambientColor = colors.navy.copy(alpha = 0.18f), spotColor = colors.navy.copy(alpha = 0.18f))
        .border(2.dp, colors.raised, shape).padding(2.dp).clip(RoundedCornerShape(14.dp)).clearAndSetSemantics {}) {
        SceneImage(photo, description = null, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0x47141E30))))
    }
}

/** The blue lift under the learn card (`0 8px 20px rgba(79,118,166,.14)`). */
@Composable
private fun Modifier.learnCardShadow(shape: Shape): Modifier {
    val tint = SignSwipeTheme.colors.accent.copy(alpha = 0.22f)
    return shadow(10.dp, shape, clip = false, ambientColor = tint, spotColor = tint)
}

/** `.tile.wide`: the quiz entry spans the row, its icon on the left. */
@Composable
private fun QuizTile(enabled: Boolean, onClick: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val title = stringResource(R.string.quiz_title)
    Row(
        // The dimming layer wraps the fill: under it, Android 8 dropped the fill once enabled changed (ButtonPaintTest).
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f).heightIn(min = 66.dp).clip(WideTile).background(colors.raised)
            .border(1.dp, Color(0xFFDFE4EA), WideTile)
            .clickable(enabled = enabled, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = title; role = Role.Button }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(36.dp).clip(SignSwipeTheme.shapes.tag).background(colors.quizHue.soft), contentAlignment = Alignment.Center) {
            Icon(SignIcons.spark, contentDescription = null, tint = colors.quizHue.ink, modifier = Modifier.size(18.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.ink,
                modifier = Modifier.alignByBaseline())
            Text(stringResource(R.string.quiz_tile_detail), style = MaterialTheme.typography.bodySmall, color = Color(0xFF5C636D),
                modifier = Modifier.alignByBaseline())
        }
    }
}

private val WideTile = RoundedCornerShape(20.dp)

/** `.tile`: an icon in a rounded square, a title and a small detail line. */
@Composable
private fun RowScope.Tile(
    icon: ImageVector,
    iconTint: Color,
    iconBackground: Color,
    title: String,
    detail: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SignSwipeTheme.colors
    Column(
        modifier.weight(1f).alpha(if (enabled) 1f else 0.4f).heightIn(min = 92.dp).clip(SignSwipeTheme.shapes.card).background(colors.tile)
            .clickable(enabled = enabled, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = description; role = Role.Button }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(34.dp).clip(SignSwipeTheme.shapes.tag).background(iconBackground), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(17.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.ink)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}
