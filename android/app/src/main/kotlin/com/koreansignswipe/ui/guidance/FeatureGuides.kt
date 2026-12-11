package com.koreansignswipe.ui.guidance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.ui.components.IconBadge
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.theme.Hue
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** A screen owns only the trigger; the activity-wide host presents one guide at a time. */
@Composable
fun FeatureGuideTrigger(guide: FeatureGuide, viewModel: FeatureGuidesViewModel = hiltViewModel()) {
    DisposableEffect(guide) {
        viewModel.enter(guide)
        onDispose { viewModel.leave(guide) }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun FeatureGuidesHost(viewModel: FeatureGuidesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state.guide == null && !state.indexOpen) return
    val colors = SignSwipeTheme.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (state.guide != null) viewModel.finish() else viewModel.closeIndex() },
        sheetState = sheet,
        sheetMaxWidth = 500.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.bg,
        contentColor = colors.ink,
        tonalElevation = 0.dp,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.border) },
    ) {
        val guide = state.guide
        key(guide) {
            if (guide != null) GuideContent(guide, viewModel::finish)
            else GuideIndex(viewModel::replay, viewModel::closeIndex)
        }
    }
}

@Composable
private fun GuideContent(guide: FeatureGuide, onFinish: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val visual = visual(guide)
    val steps = stringResource(body(guide)).split('\n').filter(String::isNotBlank)
    Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.85f)
        .padding(horizontal = 24.dp).testTag("feature-guide")) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconBadge(visual.icon, visual.hue, 60.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.guide_intro_label), style = MaterialTheme.typography.labelSmall,
                    color = visual.hue.ink, fontWeight = FontWeight.SemiBold)
                Text(stringResource(title(guide)), style = MaterialTheme.typography.headlineMedium, color = colors.ink,
                    modifier = Modifier.semantics { heading() })
            }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            steps.forEachIndexed { index, text ->
                Row(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.notice).background(colors.surface)
                    .padding(16.dp).testTag("guide-step"), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(28.dp).clip(SignSwipeTheme.shapes.round).background(visual.hue.soft).clearAndSetSemantics {},
                        contentAlignment = Alignment.Center) {
                        Text((index + 1).toString().padStart(2, '0'), color = visual.hue.ink,
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(text, color = colors.text2, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).then(if (index == steps.lastIndex) Modifier.testTag("guide-step-last") else Modifier))
                }
            }
        }
        PillButton(stringResource(R.string.guide_done), onFinish, icon = SignIcons.check,
            modifier = Modifier.padding(top = 20.dp).testTag("guide-done"))
        TextButton(onClick = onFinish, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .padding(top = 4.dp, bottom = 6.dp).testTag("guide-skip")) {
            Text(stringResource(R.string.guide_skip), color = colors.muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun GuideIndex(onChoose: (FeatureGuide) -> Unit, onClose: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.85f)
        .padding(horizontal = 24.dp).testTag("guide-index")) {
        Text(stringResource(R.string.feature_guides), style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })
        Text(stringResource(R.string.guide_index_subtitle), style = MaterialTheme.typography.bodyMedium, color = colors.muted,
            modifier = Modifier.padding(bottom = 20.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FeatureGuide.entries.forEach { guide ->
                val visual = visual(guide)
                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(SignSwipeTheme.shapes.notice).background(colors.surface)
                    .clickable(role = Role.Button) { onChoose(guide) }.padding(12.dp).testTag("guide-replay-${guide.name}"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(visual.icon, visual.hue, 40.dp)
                    Text(stringResource(title(guide)), style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Icon(SignIcons.chev, contentDescription = null, tint = colors.muted, modifier = Modifier.size(18.dp))
                }
            }
        }
        PillButton(stringResource(R.string.guide_close), onClose, modifier = Modifier.padding(top = 20.dp, bottom = 16.dp))
    }
}

private data class GuideVisual(val icon: ImageVector, val hue: Hue)

@Composable
private fun visual(guide: FeatureGuide): GuideVisual {
    val colors = SignSwipeTheme.colors
    return when (guide) {
        FeatureGuide.BROWSE -> GuideVisual(SignIcons.book, colors.browseHue)
        FeatureGuide.WORDS -> GuideVisual(SignIcons.repeat, colors.reviewHue)
        FeatureGuide.SAVED_SIGNS -> GuideVisual(SignIcons.folder, colors.interpretHue)
        FeatureGuide.CALENDAR -> GuideVisual(SignIcons.target, Hue(colors.streakBg, colors.streakInk))
        FeatureGuide.QUIZ -> GuideVisual(SignIcons.spark, colors.quizHue)
        FeatureGuide.MISSIONS -> GuideVisual(SignIcons.flag, colors.missionHue)
        FeatureGuide.INTERPRET -> GuideVisual(SignIcons.camera, colors.interpretHue)
    }
}

private fun title(guide: FeatureGuide): Int = when (guide) {
    FeatureGuide.BROWSE -> R.string.all_signs_title
    FeatureGuide.WORDS -> R.string.records_words
    FeatureGuide.SAVED_SIGNS -> R.string.records_signs
    FeatureGuide.CALENDAR -> R.string.streak_title
    FeatureGuide.QUIZ -> R.string.quiz_title
    FeatureGuide.MISSIONS -> R.string.mission_title
    FeatureGuide.INTERPRET -> R.string.interpret_title
}

private fun body(guide: FeatureGuide): Int = when (guide) {
    FeatureGuide.BROWSE -> R.string.guide_browse_body
    FeatureGuide.WORDS -> R.string.guide_words_body
    FeatureGuide.SAVED_SIGNS -> R.string.guide_saved_signs_body
    FeatureGuide.CALENDAR -> R.string.guide_calendar_body
    FeatureGuide.QUIZ -> R.string.guide_quiz_body
    FeatureGuide.MISSIONS -> R.string.guide_missions_body
    FeatureGuide.INTERPRET -> R.string.guide_interpret_body
}
