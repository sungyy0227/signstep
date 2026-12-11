package com.koreansignswipe.ui.mission

import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.ui.guidance.FeatureGuideTrigger

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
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
        ) { ScanCreditChip(viewModel.scan,enabled=!state.busy); IconAction(SignIcons.settings, stringResource(R.string.mission_access), { accessOpen = true }, enabled = !state.busy) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 4.dp, bottom = 22.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            state.selected?.let { MissionPrompt(it.prompt) }
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                TextButton(onClick=viewModel::drawMission,enabled=!state.busy,modifier=Modifier.testTag("mission-draw")) { Text(stringResource(R.string.mission_draw)) }
                TextButton(onClick={picking=!picking},enabled=!state.busy,modifier=Modifier.testTag("mission-pick")) { Text(stringResource(R.string.mission_pick)) }
            }
            if (picking) MissionListScreen(state.missions) { viewModel.select(it); picking=false }
            if (state.stage == MissionStage.LIST) {
                state.selected?.let { mission ->
                    TextButton(onClick={viewModel.select(mission.id)},modifier=Modifier.testTag("mission-start")) { Text(stringResource(R.string.mission_start_current)) }
                }
            } else {
                if (state.stage == MissionStage.RESULT)
                    MissionResultScreen(state, viewModel::retrySave, viewModel::takePhoto, viewModel::drawMission)
                else MissionCaptureScreen(state, viewModel::takePhoto, viewModel::submit)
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
            if (!state.accessReady && state.stage != MissionStage.RESULT) AccessNeeded(onSetUp = { accessOpen = true })
        }
    }
    ScanCreditDialogs(viewModel.scan,viewModel::resumeAfterReward)
    if (state.askConsent)
        AlertDialog(
            onDismissRequest = { viewModel.consent(false) },
            title = { Text(stringResource(R.string.mission_consent_title)) },
            text = { Text(stringResource(R.string.mission_consent_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.consent(true) }) {
                    Text(stringResource(R.string.mission_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.consent(false) }) {
                    Text(stringResource(R.string.mission_cancel))
                }
            },
        )
    if (state.confirmLeave)
        AlertDialog(
            onDismissRequest = viewModel::cancelLeave,
            title = { Text(stringResource(R.string.mission_leave_title)) },
            text = { Text(stringResource(R.string.mission_leave_body)) },
            confirmButton = {
                TextButton(onClick = viewModel::leave) {
                    Text(stringResource(R.string.mission_leave))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelLeave) {
                    Text(stringResource(R.string.mission_cancel))
                }
            },
        )
    if (accessOpen)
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

/** The chosen situation stays on top while the photo is taken and checked. */
@Composable
private fun MissionPrompt(prompt: String) {
    val colors = SignSwipeTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.missionHue.soft).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(SignIcons.flag, null, tint = colors.missionHue.ink, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.mission_label), style = MaterialTheme.typography.labelMedium, color = colors.missionHue.ink)
        }
        Text(prompt, style = MaterialTheme.typography.titleMedium, color = colors.ink)
    }
}

/** Capture: the hint, the photo, real progress while checking, then the next step (send, or take a photo). */
@Composable
fun MissionCaptureScreen(state: MissionUiState, onCapture: () -> Unit, onSubmit: () -> Unit) {
    val colors = SignSwipeTheme.colors
    if (state.preview == null) MissionNote(stringResource(R.string.mission_capture_hint))
    state.preview?.let { ShopPhoto(it, 300.dp) }
    if (state.busy)
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CircularProgressIndicator(color = colors.accent, trackColor = colors.accentSoft, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
            Text(stringResource(R.string.mission_checking), style = MaterialTheme.typography.titleSmall, color = colors.ink)
        }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (state.preview == null) PillButton(stringResource(R.string.mission_take_photo), onCapture, enabled = !state.busy, icon = SignIcons.camera)
        else {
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

/** Result: a status disc and title, the Korean word and meaning only when the photo decided it, then what next. */
@Composable
fun MissionResultScreen(
    state: MissionUiState,
    onSave: () -> Unit,
    onRetake: () -> Unit,
    onList: () -> Unit,
) {
    val result = state.result ?: return
    val colors = SignSwipeTheme.colors
    val (title, icon, tones) =
        when (result.verdict) {
            MissionVerdict.MATCH -> Triple(R.string.mission_correct, SignIcons.check, colors.knownSoft to colors.knownInk)
            MissionVerdict.NO_MATCH -> Triple(R.string.mission_wrong, SignIcons.close, colors.reviewSoft to colors.review)
            MissionVerdict.INSUFFICIENT -> Triple(R.string.mission_insufficient, SignIcons.eye, colors.streakBg to colors.streak)
        }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StatusDisc(icon, tones.first, tones.second)
        Text(
            stringResource(title),
            Modifier.testTag("mission-result").semantics { heading(); liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.headlineSmall, color = colors.ink,
        )
        if (result.verdict == MissionVerdict.INSUFFICIENT)
            Text(stringResource(R.string.mission_more_evidence), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
        else {
            Text(state.selected?.korean.orEmpty(), style = MaterialTheme.typography.headlineMedium.copy(localeList = LocaleList("ko")),
                color = colors.ink)
            Text(state.selected?.meaning.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = colors.text2)
            if (state.saved) MissionNote(stringResource(R.string.mission_saved), SignIcons.check)
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (result.verdict != MissionVerdict.INSUFFICIENT && !state.saved && state.error?.code == MissionError.SAVE_FAILED)
            PillButton(stringResource(R.string.mission_save_result), onSave, enabled = !state.busy)
        PillButton(stringResource(R.string.mission_another), onList, enabled = !state.busy,
            secondary = result.verdict != MissionVerdict.INSUFFICIENT && state.error?.code == MissionError.SAVE_FAILED)
        TextAction(stringResource(R.string.mission_retake), onRetake, enabled = !state.busy, color = colors.accentInk)
    }
}

@Composable
private fun StatusDisc(icon: ImageVector, fill: Color, tint: Color) =
    Box(Modifier.size(48.dp).clip(SignSwipeTheme.shapes.round).background(fill), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }

/** Secondary information: small and muted, with an optional leading glyph. */
@Composable
private fun MissionNote(text: String, icon: ImageVector? = null) {
    val colors = SignSwipeTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, null, tint = colors.knownInk, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.text2)
    }
}

/** Shown while no demo access token is saved; the app bar's settings icon opens the same dialog. */
@Composable
fun AccessNeeded(onSetUp: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.notice).background(colors.accentSoft).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.interpret_access_needed), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.accentCardInk)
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mission_access)) },
        text = {
            Column {
                Text(stringResource(R.string.mission_access_help))
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it.take(2048) },
                    label = { Text(stringResource(R.string.mission_token)) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.testTag("mission-token"),
                )
                TextButton(
                    onClick = {
                        onClear()
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.mission_delete_access))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(token)
                    onDismiss()
                },
                enabled = token.isNotBlank(),
            ) {
                Text(stringResource(R.string.mission_save_access))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.mission_cancel)) }
        },
    )
}
