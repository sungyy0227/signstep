package com.koreansignswipe.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.speech.ListenControl
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/**
 * DG-01 (confirmed design): covers the learning screen. The classified photo sits on top, then a
 * grey word card (Learning · review tomorrow, location, Korean, meaning, context, Listen) and the confirm button.
 * Back keeps the unconfirmed answer (PRD 8.2); only the button confirms it.
 */
@Composable
fun AnswerSheet(
    state: LearningUiState.AnswerPending,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onCancelFailure: () -> Unit,
    onUndo: () -> Unit = {},
) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val photoHeight = (windowHeight * SignSwipeSizes.ANSWER_PHOTO_SCREEN_SHARE).coerceIn(SignSwipeSizes.answerPhotoMin, SignSwipeSizes.answerPhotoMax)
    Column(Modifier.fillMaxSize().background(colors.bg)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SceneImage(state.card.photo, null, Modifier.fillMaxWidth().height(photoHeight).clip(shapes.card))
            Column(
                Modifier.fillMaxWidth().clip(shapes.card).background(colors.surface).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.answer_review_tomorrow), style = MaterialTheme.typography.labelSmall, color = colors.reviewInk,
                    modifier = Modifier.clip(shapes.tag).background(colors.reviewSoft).padding(horizontal = 9.dp, vertical = 3.dp))
                state.card.location?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted) }
                Text(state.answer.korean, style = MaterialTheme.typography.displayLarge.copy(fontSize = SignSwipeSizes.answerWord, localeList = LocaleList("ko")), color = colors.ink,
                    modifier = Modifier.padding(top = 4.dp))
                Text(state.answer.meaning ?: stringResource(R.string.explanation_unavailable), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold, color = colors.ink)
                state.answer.context?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.text2, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                }
                if (state.answer.isFallback) Text(stringResource(R.string.explanation_english_fallback), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                ListenControl(state.card.cardId, state.speech.korean, state.speech.available)
            }
            if (state.answer.meaning == null) {
                TextAction(stringResource(R.string.retry), onRetry, enabled = !state.saving, color = colors.errorInk)
            }
            if (state.failure == LearningFailure.ACKNOWLEDGE || state.failure == LearningFailure.UNDO) {
                ErrorNotice(stringResource(if (state.failure == LearningFailure.UNDO) R.string.error_undo else R.string.error_acknowledge)) {
                    TextAction(stringResource(R.string.retry), onRetry, enabled = !state.saving, color = colors.errorInk)
                    TextAction(stringResource(R.string.cancel), onCancelFailure, enabled = !state.saving, color = colors.errorInk)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 14.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            PillButton(stringResource(if (state.isLast) R.string.answer_results else R.string.answer_next), onNext,
                enabled = !state.saving && state.failure == null && state.answer.meaning != null && state.answer.context != null)
            if (state.canUndo) TextAction(stringResource(R.string.undo_this_swipe), onUndo, enabled = !state.saving)
        }
    }
}

