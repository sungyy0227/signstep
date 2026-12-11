package com.koreansignswipe.ui.settings

import com.koreansignswipe.ui.guidance.FeatureGuidesViewModel

import com.koreansignswipe.ui.components.SectionTitle
import com.koreansignswipe.ui.components.IconBadge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.platform.locale.LanguageChoice
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.ui.catalog.Chip
import com.koreansignswipe.ui.components.AppTab
import com.koreansignswipe.ui.components.BottomTabs
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.InfoNotice
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.navigation.ResetDialog
import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.ui.speech.ListenControl
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/**
 * SC-08: Korean voice with its sample, Quiz grading (Instant / Check first), How swiping works, Reset learning
 * progress (DG-03) and the on-device note. Voice, grading and the app language are kept by Reset.
 */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val guides: FeatureGuidesViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    PolicyBackHandler(AppNavigationState(Route.Settings, saving = state.busy)) { decision ->
        if (decision == BackDecision.Home) viewModel.openTab(AppTab.LEARN)
    }
    Column(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
            color = colors.ink, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VoiceSection(state, viewModel)
            SectionTitle(SignIcons.checkCircle, colors.quizHue, stringResource(R.string.settings_quiz_grading))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.grading_instant), state.grading == QuizGrading.INSTANT) { viewModel.chooseGrading(QuizGrading.INSTANT) }
                Chip(stringResource(R.string.grading_check), state.grading == QuizGrading.CHECK) { viewModel.chooseGrading(QuizGrading.CHECK) }
            }
            Text(stringResource(if (state.grading == QuizGrading.CHECK) R.string.grading_check_detail else R.string.grading_instant_detail),
                style = MaterialTheme.typography.bodySmall, color = colors.muted)
            LanguageSection(language.choice, viewModel::chooseLanguage)
            TextAction(stringResource(R.string.feature_guides), guides::openIndex)
            Column(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClick = viewModel::howSwipingWorks),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(SignIcons.help, colors.settingsHue, 32.dp)
                    Text(stringResource(R.string.how_swiping_works), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                        color = colors.ink, modifier = Modifier.weight(1f))
                    Icon(SignIcons.chev, contentDescription = null, tint = colors.muted, modifier = Modifier.size(18.dp))
                }
                HorizontalDivider(color = colors.line, thickness = 1.dp)
                val enabled = state.canReset && !state.busy
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).alpha(if (enabled) 1f else 0.4f)
                    .clickable(enabled = enabled, role = Role.Button, onClick = viewModel::requestReset),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(SignIcons.trash, colors.reviewHue, 32.dp)
                    Text(stringResource(R.string.reset_row), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                        color = colors.reviewInk)
                }
            }
            if (!state.canReset && !state.loading) {
                Text(stringResource(R.string.reset_nothing), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            Text(stringResource(R.string.data_note), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            if (state.resetDone) {
                InfoNotice(stringResource(R.string.reset_done), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (state.resetFailed) {
                ErrorNotice(stringResource(R.string.error_reset)) {
                    TextAction(stringResource(R.string.retry), viewModel::retryReset, enabled = !state.busy, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), viewModel::cancelFailure, enabled = !state.busy, color = colors.errorInk)
                }
            }
        }
        BottomTabs(AppTab.SETTINGS, viewModel::openTab)
    }
    if (state.confirmReset) ResetDialog(busy = state.busy, onConfirm = viewModel::confirmReset, onCancel = viewModel::cancelReset)
}

/** Single AI-generated Korean voice, normal/slow playback speed, coverage and a sample. */
@Composable
private fun VoiceSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val colors = SignSwipeTheme.colors
    val title = stringResource(R.string.settings_voice)
    SectionTitle(SignIcons.speaker, colors.browseHue, title)
    FlowRow(Modifier.semantics { contentDescription = title }, horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(stringResource(R.string.voice_typecast), state.voice == VoiceId.NORMAL) { viewModel.chooseVoice(VoiceId.NORMAL) }
        Chip(stringResource(R.string.voice_gemini), state.voice == VoiceId.SLOW) { viewModel.chooseVoice(VoiceId.SLOW) }
    }
    val detail = stringResource(R.string.voice_detail) +
        if (state.covered < state.total) " " + stringResource(R.string.voice_partial, state.covered, state.total) else ""
    Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.muted)
    state.sample?.let { ListenControl(it.cardId, it.korean, it.available) }
    if (state.voiceSaveFailed) {
        ErrorNotice(stringResource(R.string.error_voice_save)) {
            TextAction(stringResource(R.string.retry), viewModel::retryVoice, color = colors.errorInk)
        }
    }
}

/** Settings › Language (FR-24): System default and all four bundled languages. Applied at once; the platform keeps it. */
@Composable
private fun LanguageSection(choice: LanguageChoice, onChoose: (LanguageChoice) -> Unit) {
    val colors = SignSwipeTheme.colors
    val title = stringResource(R.string.settings_language)
    SectionTitle(SignIcons.globe, colors.interpretHue, title)
    FlowRow(Modifier.semantics { contentDescription = title }, horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(stringResource(R.string.language_system), choice == LanguageChoice.System) { onChoose(LanguageChoice.System) }
        Chip(stringResource(R.string.language_english), choice == LanguageChoice.Explicit("en")) { onChoose(LanguageChoice.Explicit("en")) }
        Chip(stringResource(R.string.language_japanese), choice == LanguageChoice.Explicit("ja")) { onChoose(LanguageChoice.Explicit("ja")) }
        Chip(stringResource(R.string.language_chinese_simplified), choice == LanguageChoice.Explicit("zh-CN")) { onChoose(LanguageChoice.Explicit("zh-CN")) }
        Chip(stringResource(R.string.language_chinese_traditional), choice == LanguageChoice.Explicit("zh-TW")) { onChoose(LanguageChoice.Explicit("zh-TW")) }
    }
}
