package com.koreansignswipe.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.RoundAction
import com.koreansignswipe.ui.components.RoundIcon
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.components.Tone
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow

/**
 * DG-01 over the same photo that was classified. It is modal: Back and taps outside keep the
 * unconfirmed answer (PRD 8.2); only the next/results button confirms it.
 */
@Composable
fun AnswerSheet(state: LearningUiState.AnswerPending, onNext: () -> Unit, onRetry: () -> Unit, onCancelFailure: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val photoHeight = (windowHeight * SignSwipeSizes.ANSWER_PHOTO_SCREEN_SHARE).coerceIn(SignSwipeSizes.answerPhotoMin, SignSwipeSizes.answerPhotoMax)
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.widthIn(max = SignSwipeSizes.maxContentWidth).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 24.dp)
                    .cardShadow(shapes.card, colors).clip(shapes.card).background(colors.surface).verticalScroll(rememberScrollState()),
            ) {
                SceneImage(state.card.photo, null, Modifier.fillMaxWidth().height(photoHeight))
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp)) {
                    Text(stringResource(R.string.answer_kicker), style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold, color = colors.reviewInk, modifier = Modifier.padding(bottom = 6.dp))
                    Text(state.answer.korean, style = MaterialTheme.typography.displayMedium.copy(localeList = LocaleList("ko")), color = colors.ink)
                    Text(state.answer.meaning ?: stringResource(R.string.explanation_unavailable), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold, color = colors.ink, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    state.answer.context?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.text2, modifier = Modifier.padding(bottom = 14.dp))
                    }
                    SpeechControl(state.speech)
                    Text(stringResource(R.string.answer_note), style = MaterialTheme.typography.bodySmall, color = colors.muted,
                        modifier = Modifier.padding(top = 12.dp))
                    if (state.failure == LearningFailure.ACKNOWLEDGE) {
                        ErrorNotice(stringResource(R.string.error_acknowledge)) {
                            TextAction(stringResource(R.string.retry), onRetry, enabled = !state.saving, color = colors.errorInk)
                            TextAction(stringResource(R.string.cancel), onCancelFailure, enabled = !state.saving, color = colors.errorInk)
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val label = stringResource(if (state.isLast) R.string.answer_results else R.string.answer_next)
                        RoundAction(label, label, Tone.Ink, enabled = !state.saving && state.failure == null, onClick = onNext) { tint ->
                            RoundIcon(SignIcons.arrow, tint)
                        }
                    }
                }
            }
        }
    }
}

/** Listen slot (`.speech-control`). Playback is Phase 11; without the clip it is disabled, never borrowed from the other voice. */
@Composable
private fun SpeechControl(speech: SpeechSlot) {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.listen_description, speech.korean)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.heightIn(min = 46.dp).alpha(if (speech.available) 1f else 0.4f).clip(SignSwipeTheme.shapes.pill)
                .border(2.dp, colors.ink, SignSwipeTheme.shapes.pill).background(colors.surface)
                .padding(start = 14.dp, end = 18.dp).semantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(SignIcons.speaker, contentDescription = null, tint = colors.ink, modifier = Modifier.size(SignSwipeSizes.icon))
            Text(stringResource(R.string.listen), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = colors.ink)
        }
        if (!speech.available) {
            Text(stringResource(R.string.audio_unavailable), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}
