package com.koreansignswipe.ui.mission

import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.SheetQuietAction
import com.koreansignswipe.ui.components.SheetHeader
import com.koreansignswipe.ui.components.SignSheet
import com.koreansignswipe.ui.components.ConfirmSheet
import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.ui.guidance.FeatureGuideTrigger

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.ui.credits.*
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.platform.mission.MissionCameraAccess
import com.koreansignswipe.ui.components.*
import com.koreansignswipe.ui.interpret.ShopPhoto
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/**
 * SC-14..17 field missions, in the same frame as the sign interpreter: an app bar with Back and demo access, the
 * scrolling content, and the stage's actions. The list reads as numbered cards; a chosen mission stays on top as a
 * card while the photo, the check and the result follow under it.
 */
@Composable
fun MissionScreen(onHome: () -> Unit, viewModel: MissionViewModel = hiltViewModel()) {
    FeatureGuideTrigger(FeatureGuide.MISSIONS)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    val context = LocalContext.current
    val camera = remember(context) { MissionCameraAccess(context) }
    val launcher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.TakePicture(),
            viewModel::cameraResult,
        )
    var accessOpen by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val back = {
        if (state.stage == MissionStage.LIST) {
            viewModel.leave()
            onHome()
        } else if (state.busy) viewModel.requestLeave() else viewModel.leave()
    }
    BackHandler(onBack = back)
    LaunchedEffect(state.launchCamera, state.photoKey) {
        if (state.launchCamera) {
            viewModel.cameraLaunched()
            try {
                launcher.launch(camera.uri(requireNotNull(state.photoKey)))
            } catch (_: Exception) {
                viewModel.cameraUnavailable()
            }
        }
    }
    Column(Modifier.fillMaxSize().background(colors.bg).testTag("field-missions")) {
        AppBar(
            stringResource(R.string.mission_title),
            leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), back) },
        ) { ScanCreditChip(viewModel.scan,enabled=!state.busy); if (!state.accessBundled) IconAction(SignIcons.settings, stringResource(R.string.mission_access), { accessOpen = true }, enabled = !state.busy) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 4.dp, bottom = 12.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Read top to bottom: change the mission, the mission itself, then (below, in the capture content) a hint
            // and the answer photo. After the result the mission shrinks to a reminder above the verdict.
            val selected = state.selected
            if (state.stage != MissionStage.RESULT) MissionChoices(!state.busy, viewModel::drawMission) { picking = !picking }
            if (picking) MissionListScreen(state.missions) { viewModel.select(it); picking=false }
            if (selected != null) {
                if (state.stage == MissionStage.RESULT) MissionPrompt(selected) else MissionCard(selected)
            }
            if (state.stage != MissionStage.LIST) {
                if (state.stage == MissionStage.RESULT) MissionResultScreen(state) else MissionCaptureScreen(state)
                if(state.notCharged) Text(stringResource(R.string.scan_not_charged),style=MaterialTheme.typography.bodySmall)
                state.error?.let { error ->
                    val canAct = error.code != MissionError.SAVE_FAILED && state.preview != null && !state.busy
                    val newAttempt = canAct && !error.retryable &&
                        error.code !in setOf(MissionError.ACCESS_REQUIRED, MissionError.ACCESS_EXPIRED)
                    ErrorNotice(
                        stringResource(errorText(error.code)),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        when {
                            !canAct -> Unit
                            state.retrySeconds > 0 ->
                                Text(stringResource(R.string.mission_wait, state.retrySeconds), style = MaterialTheme.typography.bodySmall,
                                    color = colors.errorInk, modifier = Modifier.padding(top = 8.dp))
                            error.retryable -> TextAction(stringResource(R.string.mission_retry), viewModel::retry, color = colors.errorInk)
                            newAttempt -> TextAction(stringResource(R.string.mission_new_attempt), viewModel::newAttempt, color = colors.errorInk)
                        }
                    }
                    if (newAttempt) MissionNote(stringResource(R.string.mission_new_attempt_hint))
                }
            }
        }
        MissionActions(
            state,
            onStart = { state.selected?.let { viewModel.select(it.id) } },
            onCapture = viewModel::takePhoto,
            onSubmit = viewModel::submit,
            onSave = viewModel::retrySave,
            onAnother = viewModel::drawMission,
            onSetUp = { accessOpen = true },
        )
    }
    ScanCreditDialogs(viewModel.scan,viewModel::resumeAfterReward)
    if (state.askConsent)
        ConfirmSheet(
            SignIcons.camera, SignSwipeTheme.colors.missionHue, stringResource(R.string.mission_title),
            stringResource(R.string.mission_consent_title), stringResource(R.string.mission_consent_body),
            stringResource(R.string.mission_continue), { viewModel.consent(true) },
            stringResource(R.string.mission_cancel), { viewModel.consent(false) },
        )
    if (state.confirmLeave)
        ConfirmSheet(
            SignIcons.back, SignSwipeTheme.colors.missionHue, stringResource(R.string.mission_title),
            stringResource(R.string.mission_leave_title), stringResource(R.string.mission_leave_body),
            stringResource(R.string.mission_leave), viewModel::leave,
            stringResource(R.string.mission_cancel), viewModel::cancelLeave, danger = true,
        )
    if (accessOpen && !state.accessBundled)
        AccessDialog(
            onSave = viewModel::saveAccess,
            onClear = viewModel::clearAccess,
            onDismiss = { accessOpen = false },
        )
}

/** What each mission asks for, as an icon (the Korean answer is never shown in the list). */
private fun missionIcon(id: String): ImageVector =
    when (id) {
        "cafe" -> SignIcons.cup
        "bakery" -> SignIcons.bread
        "bbq" -> SignIcons.grill
        "pharmacy" -> SignIcons.pill
        "hanbok-rental" -> SignIcons.hanbok
        else -> SignIcons.flag
    }

/** The list: what this is, then each situation as a card with its icon. The Korean answer is never shown here. */
@Composable
fun MissionListScreen(missions: List<FieldMission>, onSelect: (String) -> Unit) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.mission_start_title), style = MaterialTheme.typography.headlineMedium, color = colors.ink)
        Text(stringResource(R.string.mission_start_body), style = MaterialTheme.typography.bodyLarge, color = colors.text2)
    }
    if (missions.isEmpty()) MissionNote(stringResource(R.string.mission_empty))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        missions.forEach { mission ->
            Row(
                Modifier.fillMaxWidth().clip(shapes.card).background(colors.surface)
                    .clickable(role = Role.Button) { onSelect(mission.id) }
                    .testTag("mission-${mission.id}")
                    .padding(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconBadge(missionIcon(mission.id), colors.missionHue, 40.dp)
                Text(mission.prompt, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                Icon(SignIcons.chev, null, tint = colors.faint, modifier = Modifier.size(18.dp))
            }
        }
    }
    Text(stringResource(R.string.mission_online), style = MaterialTheme.typography.bodySmall, color = colors.faint)
}

/**
 * Splits a mission prompt into the situation and its closing request ("Find a place..."), so the situation can be
 * read large and the request on its own line: before the last sentence in English, after the first full stop in
 * Japanese, at the "please" clause in Chinese. A prompt it cannot split stays whole.
 */
fun splitMissionPrompt(prompt: String): Pair<String, String?> {
    val text = prompt.trim()
    listOf("，请", "，請").forEach { mark ->
        val at = text.lastIndexOf(mark)
        if (at > 0) return text.substring(0, at) + "。" to text.substring(at + 1)
    }
    val ja = text.indexOf('。')
    if (ja in 1 until text.length - 1) return text.substring(0, ja + 1) to text.substring(ja + 1)
    val en = text.lastIndexOf(". ")
    if (en > 0) return text.substring(0, en + 1) to text.substring(en + 2)
    return text to null
}

/** The chosen mission as the problem to solve: its icon and label, an in-progress mark, the situation and the request. */
@Composable
private fun MissionCard(mission: FieldMission) {
    val colors = SignSwipeTheme.colors
    val hue = colors.missionHue
    val (situation, request) = splitMissionPrompt(mission.prompt)
    Column(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(hue.soft).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(32.dp).clip(SignSwipeTheme.shapes.tag).background(colors.raised.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center) {
                Icon(missionIcon(mission.id), null, tint = hue.ink, modifier = Modifier.size(18.dp))
            }
            Text(stringResource(R.string.mission_label), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = hue.ink)
            Row(
                Modifier.clip(SignSwipeTheme.shapes.pill).background(colors.raised.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(SignIcons.clock, null, tint = colors.missionDeep, modifier = Modifier.size(13.dp))
                Text(stringResource(R.string.mission_in_progress), style = MaterialTheme.typography.labelSmall, color = colors.missionDeep)
            }
        }
        Text(situation, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 29.sp), color = colors.ink)
        request?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = colors.missionDeep) }
    }
}

/** Draw the next mission from the deck, or open the whole list: above the mission, before solving starts. */
@Composable
private fun MissionChoices(enabled: Boolean, onDraw: () -> Unit, onPick: () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MissionChip(SignIcons.repeat, stringResource(R.string.mission_draw), onDraw, enabled, Modifier.testTag("mission-draw"))
        MissionChip(SignIcons.flag, stringResource(R.string.mission_pick), onPick, enabled, Modifier.testTag("mission-pick"))
    }

@Composable
private fun MissionChip(icon: ImageVector, text: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    val colors = SignSwipeTheme.colors
    Row(
        modifier.heightIn(min = 44.dp).clip(SignSwipeTheme.shapes.pill).background(colors.missionHue.soft)
            .border(1.dp, colors.missionHue.ink.copy(alpha = 0.3f), SignSwipeTheme.shapes.pill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = colors.missionHue.ink, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.ink)
    }
}

/** After the result the mission shrinks to a one-line reminder above the photo and verdict. */
@Composable
private fun MissionPrompt(mission: FieldMission) {
    val colors = SignSwipeTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.notice).background(colors.missionHue.soft).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(missionIcon(mission.id), null, tint = colors.missionHue.ink, modifier = Modifier.size(20.dp))
        Text(mission.prompt, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
    }
}

/**
 * A hint is a button until it is opened, then the sign's first letter in its place. Only that letter is revealed,
 * never the word; it closes again when the mission changes.
 */
@Composable
private fun MissionHint(mission: FieldMission) {
    val colors = SignSwipeTheme.colors
    var open by rememberSaveable(mission.id) { mutableStateOf(false) }
    if (!open)
        Row(
            Modifier.heightIn(min = SignSwipeSizes.minTouch).clip(SignSwipeTheme.shapes.pill).background(colors.raised)
                .border(1.dp, colors.border, SignSwipeTheme.shapes.pill)
                .clickable(role = Role.Button) { open = true }.testTag("mission-hint").padding(start = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(SignIcons.bulb, null, tint = colors.missionHue.ink, modifier = Modifier.size(17.dp))
            Text(stringResource(R.string.mission_hint), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                color = colors.ink)
            Icon(SignIcons.chev, null, tint = colors.faint, modifier = Modifier.size(15.dp))
        }
    else
        Row(
            Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.notice).background(colors.surface).padding(horizontal = 14.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(SignIcons.bulb, null, tint = colors.missionHue.ink, modifier = Modifier.size(17.dp))
            Text(stringResource(R.string.mission_hint_first, mission.korean.trim().take(1)),
                style = MaterialTheme.typography.bodyMedium.copy(localeList = LocaleList("ko")), color = colors.text2)
        }
}

/** Where the answer photo will go: a dashed frame that the photo replaces once taken. */
@Composable
private fun AnswerSlot() {
    val colors = SignSwipeTheme.colors
    val line = colors.border
    Column(
        Modifier.fillMaxWidth().height(184.dp).drawBehind {
            drawRoundRect(line, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx()))),
                cornerRadius = CornerRadius(22.dp.toPx()))
        }.padding(16.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(48.dp).clip(SignSwipeTheme.shapes.round).background(colors.surface), contentAlignment = Alignment.Center) {
            Icon(SignIcons.camera, null, tint = colors.text2, modifier = Modifier.size(24.dp))
        }
        Text(stringResource(R.string.mission_answer_photo), style = MaterialTheme.typography.titleSmall, color = colors.ink)
        Text(stringResource(R.string.mission_answer_body), style = MaterialTheme.typography.bodySmall, color = colors.muted,
            textAlign = TextAlign.Center)
    }
}

/** Capture: the hint and the answer photo's place (the photo once taken), with real progress while it is checked. */
@Composable
fun MissionCaptureScreen(state: MissionUiState) {
    val colors = SignSwipeTheme.colors
    state.selected?.let { MissionHint(it) }
    val preview = state.preview
    if (preview == null) AnswerSlot()
    else Box {
        ShopPhoto(preview, 300.dp)
        Row(
            Modifier.padding(12.dp).clip(SignSwipeTheme.shapes.tag).background(colors.raised).padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(SignIcons.camera, null, tint = colors.text2, modifier = Modifier.size(12.dp))
            Text(stringResource(R.string.mission_answer_photo), style = MaterialTheme.typography.labelSmall, color = colors.ink)
        }
    }
    if (state.busy)
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CircularProgressIndicator(color = colors.accent, trackColor = colors.accentSoft, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
            Text(stringResource(R.string.mission_checking), style = MaterialTheme.typography.titleSmall, color = colors.ink)
        }
}

/**
 * Result: the photo, then one card in the verdict's colour with a status disc and title, and the Korean word and
 * meaning only when the photo decided it.
 */
@Composable
fun MissionResultScreen(state: MissionUiState) {
    val result = state.result ?: return
    val colors = SignSwipeTheme.colors
    val (title, icon, tones) =
        when (result.verdict) {
            MissionVerdict.MATCH -> Triple(R.string.mission_correct, SignIcons.check, colors.knownSoft to colors.knownInk)
            MissionVerdict.NO_MATCH -> Triple(R.string.mission_wrong, SignIcons.close, colors.reviewSoft to colors.reviewInk)
            MissionVerdict.INSUFFICIENT -> Triple(R.string.mission_insufficient, SignIcons.eye, colors.streakBg to colors.streak)
        }
    state.preview?.let { ShopPhoto(it, 240.dp, crop = true) }
    Column(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(tones.first).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusDisc(icon, colors.raised, tones.second)
            Text(
                stringResource(title),
                Modifier.testTag("mission-result").semantics { heading(); liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium, color = colors.ink,
            )
        }
        if (result.verdict == MissionVerdict.INSUFFICIENT)
            Text(stringResource(R.string.mission_more_evidence), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
        else {
            Text(state.selected?.korean.orEmpty(), style = MaterialTheme.typography.headlineMedium.copy(localeList = LocaleList("ko")),
                color = colors.ink)
            Text(state.selected?.meaning.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = colors.text2)
        }
    }
    if (result.verdict != MissionVerdict.INSUFFICIENT && state.saved) MissionNote(stringResource(R.string.mission_saved), SignIcons.check)
}

/**
 * The one fixed action area, as in the sign interpreter: the demo access line while none is saved, then the stage's
 * next step (start, take or send the photo, or what to do after the result).
 */
@Composable
fun MissionActions(
    state: MissionUiState,
    onStart: () -> Unit,
    onCapture: () -> Unit,
    onSubmit: () -> Unit,
    onSave: () -> Unit,
    onAnother: () -> Unit,
    onSetUp: () -> Unit,
) {
    val colors = SignSwipeTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 10.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val showTip = state.stage != MissionStage.LIST && state.stage != MissionStage.RESULT && state.preview == null
        if (showTip) Box(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
            MissionNote(stringResource(R.string.mission_capture_hint), SignIcons.eye, colors.missionHue.ink)
        }
        if (!state.accessReady && !state.accessBundled && state.stage != MissionStage.RESULT) AccessNeeded(onSetUp)
        when (state.stage) {
            MissionStage.LIST ->
                if (state.selected != null)
                    PillButton(stringResource(R.string.mission_start_current), onStart, Modifier.testTag("mission-start"), enabled = !state.busy)
            MissionStage.RESULT -> {
                val result = state.result
                val saveFailed = result != null && result.verdict != MissionVerdict.INSUFFICIENT && !state.saved &&
                    state.error?.code == MissionError.SAVE_FAILED
                if (saveFailed) PillButton(stringResource(R.string.mission_save_result), onSave, enabled = !state.busy)
                PillButton(stringResource(R.string.mission_another), onAnother, enabled = !state.busy, secondary = saveFailed)
                TextAction(stringResource(R.string.mission_retake), onCapture, enabled = !state.busy, color = colors.accentInk)
            }
            else ->
                if (state.preview == null) {
                    PillButton(stringResource(R.string.mission_take_photo), onCapture, enabled = !state.busy, icon = SignIcons.camera)
                    Text(stringResource(R.string.mission_online), style = MaterialTheme.typography.bodySmall, color = colors.faint)
                } else {
                    PillButton(
                        stringResource(R.string.mission_submit),
                        onSubmit,
                        Modifier.testTag("mission-submit"),
                        enabled = !state.busy && state.retrySeconds == 0 && state.error == null,
                    )
                    TextAction(stringResource(R.string.mission_retake), onCapture, enabled = !state.busy, color = colors.accentInk)
                }
        }
    }
}

@Composable
private fun StatusDisc(icon: ImageVector, fill: Color, tint: Color) =
    Box(Modifier.size(36.dp).clip(SignSwipeTheme.shapes.round).background(fill), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
    }

/** Secondary information: small and muted, with an optional leading glyph. */
@Composable
private fun MissionNote(text: String, icon: ImageVector? = null, tint: Color = SignSwipeTheme.colors.knownInk) {
    val colors = SignSwipeTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.text2)
    }
}

/** Shown above the actions while no demo access token is saved; the app bar's settings icon opens the same dialog. */
@Composable
fun AccessNeeded(onSetUp: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.notice).background(colors.surface).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.interpret_access_needed), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.text2)
        TextAction(stringResource(R.string.mission_access), onSetUp, color = colors.accentInk)
    }
}

private fun errorText(code: MissionError) =
    when (code) {
        MissionError.CREDITS_EXHAUSTED -> R.string.scan_exhausted
        MissionError.INSTALLATION_REQUIRED -> R.string.scan_update_required
        MissionError.OFFLINE -> R.string.mission_offline
        MissionError.ACCESS_REQUIRED -> R.string.mission_access_required
        MissionError.ACCESS_EXPIRED -> R.string.mission_expired
        MissionError.RATE_LIMITED,
        MissionError.IN_PROGRESS -> R.string.mission_limited
        MissionError.INVALID_PHOTO -> R.string.mission_invalid_photo
        MissionError.CAMERA_UNAVAILABLE -> R.string.mission_camera_unavailable
        MissionError.SAVE_FAILED -> R.string.mission_save_failed
        else -> R.string.mission_check_failed
    }

/** The demo access token, shared by field missions and the sign interpreter. */
@Composable
fun AccessDialog(onSave: (String) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) {
    var token by remember { mutableStateOf("") }
    val colors = SignSwipeTheme.colors
    SignSheet(onDismiss = onDismiss) {
        SheetHeader(SignIcons.settings, colors.settingsHue, null, stringResource(R.string.mission_access))
        Text(stringResource(R.string.mission_access_help), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
        OutlinedTextField(
            value = token,
            onValueChange = { token = it.take(2048) },
            label = { Text(stringResource(R.string.mission_token)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 20.dp).testTag("mission-token"),
        )
        PillButton(stringResource(R.string.mission_save_access), {
            onSave(token)
            onDismiss()
        }, enabled = token.isNotBlank())
        SheetQuietAction(stringResource(R.string.mission_delete_access), {
            onClear()
            onDismiss()
        }, color = colors.errorInk)
        SheetQuietAction(stringResource(R.string.mission_cancel), onDismiss, color = colors.muted)
    }
}
