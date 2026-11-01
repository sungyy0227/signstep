package com.koreansignswipe.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.Overlay
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.ui.components.ErrorNotice
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.RoundAction
import com.koreansignswipe.ui.components.RoundIcon
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.components.Tone
import com.koreansignswipe.ui.photo.PhotoViewer
import com.koreansignswipe.ui.photo.underPhotoViewer
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** BackPolicy reads only the kind of route; the session itself comes from the store. */
private val LearningRoute = Route.Learning(SessionId("current"))

/** Callbacks of the learning screens, so the content can be shown without a ViewModel in UI tests. */
data class LearningActions(
    /** A swipe; [choose] is the same choice from the round buttons. */
    val classify: (LearningStatus) -> Unit = {},
    val choose: (LearningStatus) -> Unit = classify,
    val peek: (Boolean) -> Unit = {},
    val acknowledge: () -> Unit = {},
    val retry: () -> Unit = {},
    val cancelFailure: () -> Unit = {},
    val close: () -> Unit = {},
    val finishSummary: () -> Unit = {},
    val undo: () -> Unit = {},
    val correct: () -> Unit = {},
    val openPhoto: () -> Unit = {},
    val closePhoto: () -> Unit = {},
    val reviewAgain: () -> Unit = {},
    val photoFailed: (com.koreansignswipe.domain.model.CardId) -> Unit = {},
    val retryPhoto: () -> Unit = {},
    val skipPhoto: () -> Unit = {},
)

@Composable
fun LearningScreen(viewModel: LearningViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LearningContent(state, LearningActions(
        classify = { viewModel.classify(it) },
        choose = { viewModel.classify(it, viaButton = true) },
        peek = viewModel::peek, acknowledge = viewModel::acknowledgeAnswer, retry = viewModel::retry,
        cancelFailure = viewModel::cancelFailure, close = viewModel::close, finishSummary = viewModel::finishSummary,
        undo = viewModel::undo, correct = viewModel::correctToReview, openPhoto = viewModel::openPhoto, closePhoto = viewModel::closePhoto,
        reviewAgain = viewModel::reviewAgain, photoFailed = viewModel::photoFailed, retryPhoto = viewModel::retryPhoto,
        skipPhoto = viewModel::skipPhoto,
    ))
}

@Composable
fun LearningContent(state: LearningUiState, actions: LearningActions) {
    val nav = AppNavigationState(
        route = LearningRoute,
        overlay = if ((state as? LearningUiState.Question)?.viewer != null) Overlay.PHOTO else Overlay.NONE,
        answerPending = state is LearningUiState.AnswerPending,
        saving = when (state) {
            is LearningUiState.Question -> state.saving
            is LearningUiState.AnswerPending -> state.saving
            is LearningUiState.Summary -> state.saving
            else -> false
        },
        summary = state is LearningUiState.Summary,
    )
    PolicyBackHandler(nav) { decision ->
        when (decision) {
            BackDecision.ClosePhoto -> actions.closePhoto()
            BackDecision.LeaveLearning -> actions.close()
            BackDecision.LeaveSummary -> actions.finishSummary()
            else -> Unit // KeepAnswer, WaitForSave
        }
    }
    when (state) {
        LearningUiState.Loading -> Unit
        LearningUiState.ReadFailure -> Message(stringResource(R.string.read_error), actions.close, actions.retry)
        LearningUiState.Empty -> Message(stringResource(R.string.empty_session), actions.close)
        is LearningUiState.Question -> Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().underPhotoViewer(state.viewer != null)) { Question(state, actions) }
            state.viewer?.let { PhotoViewer(it.photo, stringResource(R.string.sign_photo_description), actions.closePhoto) }
        }
        is LearningUiState.AnswerPending -> AnswerSheet(state, onNext = actions.acknowledge, onRetry = actions.retry,
            onCancelFailure = actions.cancelFailure, onUndo = actions.undo)
        is LearningUiState.Summary -> SessionSummaryScreen(state, actions.finishSummary, onUndo = actions.undo,
            onRetry = actions.retry, onCancelFailure = actions.cancelFailure, onReviewAgain = actions.reviewAgain)
    }
}

/**
 * SC-04 (confirmed design): close · `i / n` · Undo, a thin green progress line, the question, the
 * swipeable deck and two round answer buttons. The swipe frame is this whole screen, fixed in the window.
 */
@Composable
private fun Question(state: LearningUiState.Question, actions: LearningActions) {
    val colors = SignSwipeTheme.colors
    val locked = state.saving || state.failure != null || state.photoUnavailable
    var frame by remember { mutableStateOf<Rect?>(null) }
    Column(Modifier.fillMaxSize().onGloballyPositioned { frame = it.boundsInWindow() }) {
        Row(Modifier.fillMaxWidth().heightIn(min = SignSwipeSizes.appBar).padding(start = 8.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconAction(SignIcons.close, stringResource(R.string.close_learning), actions.close, enabled = !state.saving)
            val description = stringResource(R.string.sign_count_description, state.header.index, state.header.total)
            Text(stringResource(R.string.sign_count, state.header.index, state.header.total), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, color = colors.ink, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { contentDescription = description })
            TextAction(stringResource(R.string.undo), actions.undo, enabled = state.canUndo && !state.saving,
                color = if (state.canUndo) colors.ink else colors.faint)
        }
        SessionTrack(state.header.done, state.header.total)
        Box(Modifier.weight(1f).padding(horizontal = SignSwipeSizes.screenPadding)) {
            Column(Modifier.fillMaxSize()) {
                Text(stringResource(R.string.question), style = MaterialTheme.typography.headlineSmall, color = colors.ink,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp))
                CardDeck(state.deck, swipeEnabled = !locked, frame = { frame }, onSwipe = actions.classify, onPeek = actions.peek,
                    modifier = Modifier.weight(1f).heightIn(min = SignSwipeSizes.deckMinHeight).fillMaxWidth(),
                    onOpenPhoto = actions.openPhoto,
                    photo = PhotoStatus(state.photoUnavailable, state.photoAttempt, enabled = !state.saving,
                        onFailed = actions.photoFailed, onRetry = actions.retryPhoto, onSkip = actions.skipPhoto))
                val error = when (state.failure) {
                    LearningFailure.CLASSIFY -> R.string.error_classify
                    LearningFailure.UNDO -> R.string.error_undo
                    LearningFailure.CORRECT -> R.string.error_correct
                    LearningFailure.SKIP -> R.string.error_skip
                    LearningFailure.ACKNOWLEDGE, LearningFailure.START, null -> null
                }
                if (error != null) {
                    ErrorNotice(stringResource(error), Modifier.padding(top = 30.dp)) {
                        TextAction(stringResource(R.string.retry), actions.retry, enabled = !state.saving, color = colors.errorInk)
                        TextAction(stringResource(R.string.cancel), actions.cancelFailure, enabled = !state.saving, color = colors.errorInk)
                    }
                }
            }
            state.peek?.let { Peek(it, Modifier.align(Alignment.BottomCenter)) }
            state.knownCheck?.let { CheckToast(it, enabled = !state.saving, onNotKnown = actions.correct, modifier = Modifier.align(Alignment.BottomCenter)) }
        }
        Column(Modifier.fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 40.dp, bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SignSwipeSizes.roundGap, Alignment.CenterHorizontally)) {
                RoundAction(stringResource(R.string.classify_review_label), stringResource(R.string.classify_review_description), Tone.Review,
                    enabled = !locked, onClick = { actions.choose(LearningStatus.REVIEW) }) { tint -> RoundIcon(SignIcons.closeBold, tint) }
                RoundAction(stringResource(R.string.classify_known_label), stringResource(R.string.classify_known_label), Tone.Known,
                    enabled = !locked, onClick = { actions.choose(LearningStatus.KNOWN) }) { tint -> RoundIcon(SignIcons.checkBold, tint) }
            }
            Text(stringResource(R.string.quiz_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

/**
 * `.peek`: the held right swipe's meaning, fixed on the screen (not on the tilted card). It is not
 * part of the accessibility tree; TalkBack users get the same chance after "I know it" (Phase 7).
 */
@Composable
private fun Peek(answer: Answer, modifier: Modifier) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.banner
    Column(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)
            .clearAndSetSemantics { testTag = "peek" }
            .shadow(12.dp, shape).clip(shape).background(colors.raised).border(2.dp, colors.known, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(answer.korean, style = MaterialTheme.typography.displayMedium.copy(localeList = LocaleList("ko")), color = colors.ink)
        if (answer.isFallback) Text(stringResource(R.string.explanation_english_fallback), style = MaterialTheme.typography.bodySmall)
        Text(answer.meaning ?: stringResource(R.string.explanation_unavailable), style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp),
            fontWeight = FontWeight.SemiBold, color = colors.knownInk)
        Text(stringResource(R.string.peek_hint), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
            color = colors.muted, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * `.check-toast`: after the I know it button, the meaning for four seconds with "I didn't know".
 * TalkBack reads it as a polite status update.
 */
@Composable
private fun CheckToast(check: KnownCheck, enabled: Boolean, onNotKnown: () -> Unit, modifier: Modifier) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.pill
    Row(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 14.dp).testTag("known-check")
            .shadow(12.dp, shape).clip(shape).background(colors.ink).padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, localeList = LocaleList("ko"))) { append(check.korean) }
                append("  ")
                append(check.meaning ?: "")
            },
            style = MaterialTheme.typography.bodyMedium, color = colors.raised, maxLines = 2, modifier = Modifier.weight(1f),
        )
        TextAction(stringResource(R.string.not_known), onNotKnown, enabled = enabled, color = colors.checkAction)
    }
}

@Composable
private fun SessionTrack(done: Int, total: Int) {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.session_progress_description)
    Row(Modifier.padding(horizontal = SignSwipeSizes.screenPadding).padding(top = 6.dp).fillMaxWidth().height(4.dp)
        .clip(SignSwipeTheme.shapes.pill).background(colors.line).semantics { contentDescription = description }) {
        if (done > 0) Box(Modifier.weight(done.toFloat()).fillMaxHeight().background(colors.accentMid))
        if (total - done > 0) Spacer(Modifier.weight((total - done).toFloat()))
    }
}

@Composable
private fun Message(text: String, onHome: () -> Unit, onRetry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(horizontal = SignSwipeSizes.screenPadding, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge, color = SignSwipeTheme.colors.ink, textAlign = TextAlign.Center)
        onRetry?.let { PillButton(stringResource(R.string.retry), it) }
        PillButton(stringResource(R.string.back_to_home), onHome)
    }
}
