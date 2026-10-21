package com.koreansignswipe.ui.learning

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.RoundAction
import com.koreansignswipe.ui.components.RoundIcon
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.components.Tone
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** Callbacks of the learning screens, so the content can be shown without a ViewModel in UI tests. */
data class LearningActions(
    val classify: (LearningStatus) -> Unit = {},
    val acknowledge: () -> Unit = {},
    val retry: () -> Unit = {},
    val cancelFailure: () -> Unit = {},
    val close: () -> Unit = {},
    val finishSummary: () -> Unit = {},
)

@Composable
fun LearningScreen(viewModel: LearningViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LearningContent(state, LearningActions(viewModel::classify, viewModel::acknowledgeAnswer, viewModel::retry,
        viewModel::cancelFailure, viewModel::close, viewModel::finishSummary))
}

@Composable
fun LearningContent(state: LearningUiState, actions: LearningActions) {
    when (state) {
        LearningUiState.Loading -> Unit
        LearningUiState.ReadFailure -> Message(stringResource(R.string.read_error), actions.close)
        LearningUiState.Empty -> Message(stringResource(R.string.empty_session), actions.close)
        is LearningUiState.Question -> Deck(state.header, state.deck, state.saving, state.failure, actions)
        is LearningUiState.AnswerPending -> {
            Deck(state.header, listOf(state.card), saving = true, failure = null, actions = actions)
            AnswerSheet(state, onNext = actions.acknowledge, onRetry = actions.retry, onCancelFailure = actions.cancelFailure)
        }
        is LearningUiState.Summary -> SessionSummaryScreen(state, actions.finishSummary)
    }
}

/** SC-04: header, progress, question, deck and both choice buttons (`.quiz-body`, `.learn-footer`). */
@Composable
private fun Deck(header: SessionHeader, deck: List<DeckCard>, saving: Boolean, failure: LearningFailure?, actions: LearningActions) {
    val colors = SignSwipeTheme.colors
    val locked = saving || failure != null
    Column(Modifier.fillMaxSize()) {
        AppBar(
            header.categoryName ?: stringResource(R.string.learning_review_title),
            leading = { IconAction(SignIcons.close, stringResource(R.string.close_learning), actions.close, enabled = !saving) },
        ) {
            val description = stringResource(R.string.sign_count_description, header.index, header.total)
            Text(stringResource(R.string.sign_count, header.index, header.total), style = MaterialTheme.typography.labelMedium,
                color = colors.muted, modifier = Modifier.padding(horizontal = 6.dp).semantics { contentDescription = description })
            // Undo is wired in Phase 7.
            TextAction(stringResource(R.string.undo), {}, enabled = false, color = colors.ink)
        }
        SessionTrack(header.done, header.total)
        Column(Modifier.weight(1f).padding(horizontal = SignSwipeSizes.screenPadding)) {
            Text(stringResource(R.string.question), style = MaterialTheme.typography.titleMedium, color = colors.ink,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp))
            CardDeck(deck, Modifier.weight(1f).heightIn(min = SignSwipeSizes.deckMinHeight).fillMaxWidth())
            if (failure == LearningFailure.CLASSIFY) {
                ErrorNotice(stringResource(R.string.error_classify), Modifier.padding(top = 30.dp)) {
                    TextAction(stringResource(R.string.retry), actions.retry, enabled = !saving, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), actions.cancelFailure, enabled = !saving, color = colors.errorInk)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 36.dp, bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SignSwipeSizes.roundGap, Alignment.CenterHorizontally)) {
                RoundAction(stringResource(R.string.classify_review_label), stringResource(R.string.classify_review_description), Tone.Review,
                    enabled = !locked, onClick = { actions.classify(LearningStatus.REVIEW) }) { tint -> RoundIcon(SignIcons.back, tint) }
                RoundAction(stringResource(R.string.classify_known_label), stringResource(R.string.classify_known_label), Tone.Known,
                    enabled = !locked, onClick = { actions.classify(LearningStatus.KNOWN) }) { tint -> RoundIcon(SignIcons.check, tint) }
            }
            Text(stringResource(R.string.quiz_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

@Composable
private fun SessionTrack(done: Int, total: Int) {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.session_progress_description)
    Row(Modifier.padding(horizontal = SignSwipeSizes.screenPadding).padding(top = 6.dp).fillMaxWidth().height(4.dp)
        .clip(SignSwipeTheme.shapes.pill).background(colors.line).semantics { contentDescription = description }) {
        if (done > 0) Box(Modifier.weight(done.toFloat()).fillMaxHeight().background(colors.ink))
        if (total - done > 0) Spacer(Modifier.weight((total - done).toFloat()))
    }
}

@Composable
private fun Message(text: String, onHome: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = SignSwipeSizes.screenPadding, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge, color = SignSwipeTheme.colors.ink, textAlign = TextAlign.Center)
        PillButton(stringResource(R.string.back_to_home), onHome)
    }
}
