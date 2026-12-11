package com.koreansignswipe.ui.quiz

import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.ui.guidance.FeatureGuideTrigger

import com.koreansignswipe.ui.components.IconBadge
import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.ui.speech.ListenControl
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.QuizItemType
import com.koreansignswipe.domain.model.QuizMode
import com.koreansignswipe.ui.catalog.Chip
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.ReplaceSessionDialog
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** SC-11 setup → SC-12 questions → SC-13 result, all from the one Activity-scoped [QuizViewModel]. */
@Composable
fun QuizScreen(viewModel: QuizViewModel = hiltViewModel()) {
    FeatureGuideTrigger(FeatureGuide.QUIZ)
    LaunchedEffect(viewModel) { viewModel.open() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PolicyBackHandler(AppNavigationState(Route.Quiz, saving = state.question?.saving == true)) {
        if (it == BackDecision.LeaveQuiz) viewModel.leave()
    }
    when (state.stage) {
        QuizStage.START -> QuizStart(state, viewModel)
        QuizStage.QUESTION -> state.question?.let { QuizQuestion(it, viewModel) }
        QuizStage.RESULT -> state.result?.let { QuizResult(it, state, viewModel) }
    }
    if (state.leavePrompt) LeaveDialog(state.question?.answeredCount ?: 0, viewModel::confirmLeave, viewModel::cancelLeave)
    if (state.replacePrompt) {
        ReplaceSessionDialog(onContinue = viewModel::continueSession, onStartNew = viewModel::confirmReplace,
            onCancel = viewModel::cancelReplace, busy = false)
    }
}

@Composable
private fun QuizStart(state: QuizUiState, viewModel: QuizViewModel) {
    val colors = SignSwipeTheme.colors
    val start = state.start
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(R.string.quiz_title), leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), viewModel::leave) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding)) {
            Text(stringResource(R.string.quiz_lead), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), color = colors.text2,
                modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
            val modesLabel = stringResource(R.string.quiz_mode_group)
            Column(Modifier.semantics { contentDescription = modesLabel }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                start.modes.forEach { mode -> ModeOption(mode, mode.mode == start.mode) { viewModel.setMode(mode.mode) } }
            }
            if (start.mode == QuizMode.CATEGORY) {
                val categoriesLabel = stringResource(R.string.quiz_category_group)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp).semantics { contentDescription = categoriesLabel },
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    start.categories.forEach { c -> Chip("${c.name} ${c.count}", c.id == start.category) { viewModel.setCategory(c.id) } }
                }
            }
            val info = when {
                state.unavailable -> stringResource(R.string.quiz_unavailable)
                start.available == 0 && start.mode == QuizMode.MISTAKE -> stringResource(R.string.quiz_no_mistakes)
                start.available == 0 -> stringResource(R.string.quiz_none)
                start.available < 10 -> pluralStringResource(R.plurals.quiz_short, start.available, start.available)
                else -> stringResource(R.string.quiz_full, start.length)
            }
            Text(info, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = colors.text2,
                modifier = Modifier.padding(top = 12.dp, bottom = 2.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Text(stringResource(if (start.grading == QuizGrading.CHECK) R.string.quiz_grading_note_check else R.string.quiz_grading_note_instant),
                style = MaterialTheme.typography.bodySmall, color = colors.muted)
            if (state.readFailure) ErrorNotice(stringResource(R.string.read_error))
        }
        PillButton(stringResource(R.string.quiz_start), viewModel::start, enabled = start.canStart && !state.readFailure, icon = SignIcons.play,
            modifier = Modifier.padding(horizontal = SignSwipeSizes.screenPadding, vertical = 18.dp))
    }
}

/** `.mode-option`: name and hint on the left, how many words it could ask on the right; the active one outlined. */
@Composable
private fun ModeOption(mode: ModeCount, active: Boolean, onClick: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.notice
    val (name, hint) = when (mode.mode) {
        QuizMode.RANDOM -> R.string.quiz_mode_random to R.string.quiz_mode_random_hint
        QuizMode.MISTAKE -> R.string.quiz_mode_mistake to R.string.quiz_mode_mistake_hint
        QuizMode.CATEGORY -> R.string.quiz_mode_category to R.string.quiz_mode_category_hint
    }
    val (icon, hue) = when (mode.mode) {
        QuizMode.RANDOM -> SignIcons.shuffle to colors.quizHue
        QuizMode.MISTAKE -> SignIcons.target to colors.reviewHue
        QuizMode.CATEGORY -> SignIcons.folder to colors.browseHue
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(shape).background(if (active) colors.raised else colors.surface)
            .border(2.dp, if (active) colors.accent else Color.Transparent, shape)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { selected = active }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBadge(icon, hue, 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(name), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.ink)
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        Box(Modifier.widthIn(min = 32.dp).height(32.dp).clip(SignSwipeTheme.shapes.pill).background(if (active) colors.accent else colors.tileIcon)
            .padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(mode.count.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = if (active) colors.raised else colors.ink)
        }
    }
}

@Composable
private fun QuizQuestion(q: QuizQuestionState, viewModel: QuizViewModel) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = SignSwipeSizes.appBar).padding(start = 8.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconAction(SignIcons.close, stringResource(R.string.leave_quiz), viewModel::leave, enabled = !q.saving)
            val description = stringResource(R.string.question_count_description, q.index + 1, q.total)
            Text(stringResource(R.string.sign_count, q.index + 1, q.total), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = colors.ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).semantics { contentDescription = description })
            Spacer(Modifier.size(SignSwipeSizes.minTouch))
        }
        val progress = stringResource(R.string.quiz_progress_description)
        Row(Modifier.padding(horizontal = SignSwipeSizes.screenPadding).padding(top = 6.dp).fillMaxWidth().height(4.dp)
            .clip(SignSwipeTheme.shapes.pill).background(colors.line).semantics { contentDescription = progress }) {
            if (q.answeredCount > 0) Box(Modifier.weight(q.answeredCount.toFloat()).fillMaxHeight().background(colors.accentMid))
            if (q.total - q.answeredCount > 0) Spacer(Modifier.weight((q.total - q.answeredCount).toFloat()))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding)) {
            Text(stringResource(if (q.type == QuizItemType.SITUATION) R.string.quiz_type_situation else R.string.quiz_type_definition).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp), fontWeight = FontWeight.Bold, color = colors.muted,
                modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
            Text(q.prompt, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 29.sp), fontWeight = FontWeight.SemiBold,
                color = colors.ink, modifier = Modifier.padding(bottom = 20.dp))
            val choices = stringResource(R.string.quiz_choices)
            Column(Modifier.semantics { contentDescription = choices }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                q.options.forEachIndexed { i, option -> Option(option, i, enabled = !q.answered && !q.saving) { viewModel.pick(i) } }
            }
            q.feedback?.let { feedback ->
                val right = q.correct == true
                Column(Modifier.fillMaxWidth().padding(top = 16.dp).clip(SignSwipeTheme.shapes.notice)
                    .background(if (right) colors.knownFeedback else colors.reviewFeedback).padding(horizontal = 16.dp, vertical = 14.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val tone = if (right) colors.knownDeep else colors.reviewFeedbackInk
                    Text(stringResource(if (right) R.string.quiz_correct else R.string.quiz_not_quite), style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, color = tone)
                    Text("${feedback.korean} · ${feedback.meaning ?: stringResource(R.string.explanation_unavailable)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, localeList = LocaleList("ko")), color = tone)
                    ListenControl(feedback.cardId, feedback.korean, feedback.audioAvailable, Modifier.padding(top = 4.dp))
                }
            }
            if (q.failed) {
                ErrorNotice(stringResource(R.string.error_quiz_answer)) {
                    TextAction(stringResource(R.string.retry), viewModel::retry, enabled = !q.saving, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), viewModel::cancelFailure, enabled = !q.saving, color = colors.errorInk)
                }
            }
        }
        val footer = Modifier.padding(horizontal = SignSwipeSizes.screenPadding, vertical = 18.dp)
        when {
            q.answered -> PillButton(stringResource(if (q.isLast) R.string.quiz_see_results else R.string.quiz_next), viewModel::next,
                enabled = !q.saving, modifier = footer)
            q.grading == QuizGrading.CHECK -> PillButton(stringResource(R.string.quiz_check), viewModel::check, enabled = q.canCheck && !q.saving, modifier = footer)
        }
    }
}

/** `.quiz-option`: grey; outlined when picked; green right answer with ✓, red wrong pick with ✕, the rest faded. */
@Composable
private fun Option(option: QuizOptionView, index: Int, enabled: Boolean, onClick: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.notice
    val (background, border, text) = when (option.look) {
        OptionLook.PLAIN -> Triple(colors.surface, Color.Transparent, colors.ink)
        OptionLook.PICKED -> Triple(colors.raised, colors.accent, colors.ink)
        OptionLook.CORRECT -> Triple(colors.knownSoft, colors.known, colors.knownInk)
        OptionLook.WRONG -> Triple(colors.reviewSoft, colors.review, colors.reviewInk)
        OptionLook.DIM -> Triple(colors.surface, Color.Transparent, colors.faint)
    }
    val description = stringResource(R.string.quiz_option_description, option.korean, index + 1)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(shape).background(background).border(2.dp, border, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description; selected = option.look == OptionLook.PICKED }
            .testTag("quiz-option-$index").padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(option.korean, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, localeList = LocaleList("ko")),
            fontWeight = FontWeight.Medium, color = text, modifier = Modifier.weight(1f))
        when (option.look) {
            OptionLook.CORRECT -> Icon(SignIcons.check, contentDescription = null, tint = colors.knownInk, modifier = Modifier.size(20.dp))
            OptionLook.WRONG -> Icon(SignIcons.close, contentDescription = null, tint = colors.reviewInk, modifier = Modifier.size(20.dp))
            else -> Unit
        }
    }
}

@Composable
private fun QuizResult(result: QuizResultState, state: QuizUiState, viewModel: QuizViewModel) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxSize()) {
        AppBar("", leading = { IconAction(SignIcons.close, stringResource(R.string.close_results), viewModel::leave) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.quiz_complete), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = colors.ink)
            Text(stringResource(R.string.quiz_score, result.correct, result.total), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("${result.rate}%", stringResource(R.string.quiz_accuracy), colors.knownSoft, colors.knownDeep, Modifier.weight(1f))
                Stat(result.wrong.size.toString(), stringResource(R.string.quiz_to_review), colors.reviewSoft, colors.reviewDeep, Modifier.weight(1f))
            }
            if (result.wrong.isNotEmpty()) {
                val description = stringResource(R.string.quiz_missed_list)
                Column(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(horizontal = 18.dp, vertical = 4.dp)
                    .semantics { contentDescription = description }) {
                    result.wrong.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = colors.lineSoft, thickness = 1.dp)
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.korean, style = MaterialTheme.typography.titleLarge.copy(localeList = LocaleList("ko")), color = colors.ink, modifier = Modifier.weight(1f))
                            Text(item.meaning ?: stringResource(R.string.explanation_unavailable), style = MaterialTheme.typography.labelMedium, color = colors.text2)
                        }
                    }
                }
            } else {
                Text(stringResource(R.string.quiz_no_wrong), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            if (state.startFailed) ErrorNotice(stringResource(R.string.error_start))
        }
        Column(Modifier.padding(horizontal = SignSwipeSizes.screenPadding, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (result.wrong.isNotEmpty()) PillButton(stringResource(R.string.quiz_review_wrong), viewModel::reviewWrong, secondary = true)
            PillButton(stringResource(R.string.quiz_play_again), viewModel::playAgain)
            TextAction(stringResource(R.string.back_to_home), viewModel::confirmLeave)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, background: Color, tone: Color, modifier: Modifier) {
    Column(modifier.clip(SignSwipeTheme.shapes.notice).background(background).padding(14.dp).semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = tone)
        Text(label, style = MaterialTheme.typography.bodySmall, color = tone)
    }
}

/** "Leave this quiz?": answers are saved; the remaining questions are dropped. */
@Composable
private fun LeaveDialog(answered: Int, onLeave: () -> Unit, onStay: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Dialog(onDismissRequest = onStay) {
        Column(Modifier.widthIn(max = 340.dp).clip(SignSwipeTheme.shapes.card).background(colors.bg).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.leave_quiz_title), style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Text(pluralStringResource(R.plurals.leave_quiz_body, answered, answered), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            PillButton(stringResource(R.string.leave_quiz), onLeave, modifier = Modifier.padding(top = 10.dp))
            TextAction(stringResource(R.string.keep_going), onStay, modifier = Modifier.fillMaxWidth())
        }
    }
}
