package com.koreansignswipe.ui.interpret

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.platform.mission.MissionCameraAccess
import com.koreansignswipe.ui.components.*
import com.koreansignswipe.ui.mission.AccessDialog
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/**
 * SC-18: photograph a storefront, then read what kind of shop it is (FR-37). Built like the answer sheet:
 * the photo in a rounded card, a grey card with the result, and the main action fixed at the bottom.
 */
@Composable
fun InterpretScreen(onHome: () -> Unit, viewModel: InterpretViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    val context = LocalContext.current
    val camera = remember(context) { MissionCameraAccess(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), viewModel::cameraResult)
    var accessOpen by rememberSaveable { mutableStateOf(false) }
    val back = {
        if (state.busy) viewModel.requestLeave()
        else {
            viewModel.leave()
            onHome()
        }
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
    Column(Modifier.fillMaxSize().background(colors.bg).testTag("interpret")) {
        AppBar(stringResource(R.string.interpret_title), leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), back) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.preview == null) {
                GuideCard()
                ExampleCard()
            }
            else Photo(state.preview!!, analyzing = state.stage == InterpretStage.UPLOADING, compact = state.stage == InterpretStage.RESULT)
            if (state.stage == InterpretStage.RESULT) Result(state)
            else if (state.preview != null && state.stage == InterpretStage.PREVIEW && state.error == null)
                Text(stringResource(R.string.interpret_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            state.error?.let { error ->
                ErrorNotice(
                    stringResource(errorText(error.code)),
                    Modifier.testTag("interpret-error").semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    if (state.retrySeconds > 0)
                        Text(stringResource(R.string.mission_wait, state.retrySeconds), style = MaterialTheme.typography.bodySmall, color = colors.errorInk,
                            modifier = Modifier.padding(top = 8.dp))
                    else if (error.retryable && state.preview != null && !state.busy)
                        TextAction(stringResource(R.string.retry), viewModel::retry, color = colors.errorInk)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 10.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                state.stage == InterpretStage.PREVIEW && state.error == null -> {
                    PillButton(stringResource(R.string.interpret_submit), viewModel::submit, Modifier.testTag("interpret-submit"),
                        enabled = !state.busy && state.retrySeconds == 0)
                    PillButton(stringResource(R.string.mission_retake), viewModel::takePhoto, enabled = !state.busy, secondary = true)
                }
                state.stage == InterpretStage.UPLOADING -> PillButton(stringResource(R.string.interpret_submit), {}, enabled = false)
                state.stage == InterpretStage.RESULT ->
                    PillButton(
                        stringResource(
                            if (state.result?.status == InterpretStatus.IDENTIFIED) R.string.interpret_take_another else R.string.mission_retake
                        ),
                        viewModel::takePhoto, enabled = !state.busy,
                    )
                else -> PillButton(
                    stringResource(if (state.preview == null) R.string.mission_take_photo else R.string.mission_retake),
                    viewModel::takePhoto, enabled = !state.busy,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.accessReady)
                    Icon(SignIcons.check, null, tint = colors.knownInk, modifier = Modifier.size(16.dp))
                TextAction(
                    stringResource(if (state.accessReady) R.string.mission_access_ready else R.string.mission_access),
                    { accessOpen = true }, enabled = !state.busy,
                    color = if (state.accessReady) colors.knownInk else colors.accentInk,
                )
            }
        }
    }
    if (state.askConsent)
        AlertDialog(
            onDismissRequest = { viewModel.consent(false) },
            title = { Text(stringResource(R.string.interpret_consent_title)) },
            text = { Text(stringResource(R.string.interpret_consent_body)) },
            confirmButton = { TextButton(onClick = { viewModel.consent(true) }) { Text(stringResource(R.string.mission_continue)) } },
            dismissButton = { TextButton(onClick = { viewModel.consent(false) }) { Text(stringResource(R.string.mission_cancel)) } },
        )
    if (state.confirmLeave)
        AlertDialog(
            onDismissRequest = viewModel::cancelLeave,
            title = { Text(stringResource(R.string.interpret_leave_title)) },
            text = { Text(stringResource(R.string.interpret_leave_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.leave()
                    onHome()
                }) { Text(stringResource(R.string.interpret_leave)) }
            },
            dismissButton = { TextButton(onClick = viewModel::cancelLeave) { Text(stringResource(R.string.mission_cancel)) } },
        )
    if (accessOpen) AccessDialog(onSave = viewModel::saveAccess, onClear = viewModel::clearAccess, onDismiss = { accessOpen = false })
}

/** Before the first photo: what to photograph, on the home screen's blue card. */
@Composable
private fun GuideCard() {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Column(
        Modifier.fillMaxWidth().clip(shapes.card).background(colors.accentCard).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(52.dp).clip(shapes.round).background(colors.navy), contentAlignment = Alignment.Center) {
            Icon(SignIcons.eye, null, tint = colors.raised, modifier = Modifier.size(24.dp))
        }
        Text(stringResource(R.string.interpret_guide_title), style = MaterialTheme.typography.headlineSmall, color = colors.accentCardInk)
        Text(stringResource(R.string.interpret_hint), style = MaterialTheme.typography.bodyMedium, color = colors.accentCardText)
        Text(
            stringResource(R.string.mission_online),
            style = MaterialTheme.typography.labelSmall, color = colors.accentInk,
            modifier = Modifier.clip(shapes.tag).background(colors.raised).padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

/** A bundled street photo that shows what a good capture looks like: one shop, sign and storefront together. */
@Composable
private fun ExampleCard() {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Box(Modifier.fillMaxWidth().height(220.dp).clip(shapes.card).background(colors.surface)) {
        SceneImage(AssetId("g02"), stringResource(R.string.interpret_example_description), Modifier.matchParentSize())
        Row(
            Modifier.padding(12.dp).clip(shapes.tag).background(colors.raised).padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(SignIcons.check, null, tint = colors.knownInk, modifier = Modifier.size(12.dp))
            Text(stringResource(R.string.interpret_example), style = MaterialTheme.typography.labelSmall, color = colors.ink)
        }
    }
}

/** The normalised photo, uncropped on a grey card; a scrim and progress while it is being read. */
@Composable
private fun Photo(bytes: ByteArray, analyzing: Boolean, compact: Boolean) {
    val colors = SignSwipeTheme.colors
    val bitmap = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() } ?: return
    Box(
        Modifier.fillMaxWidth().height(if (compact) 200.dp else 320.dp).clip(SignSwipeTheme.shapes.card).background(colors.back),
        contentAlignment = Alignment.Center,
    ) {
        Image(bitmap, stringResource(R.string.mission_preview), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        if (analyzing)
            Column(
                Modifier.matchParentSize().background(colors.scrim).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(color = colors.raised, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                Text(stringResource(R.string.interpret_analyzing), style = MaterialTheme.typography.labelLarge, color = colors.raised,
                    modifier = Modifier.padding(top = 12.dp))
            }
    }
}

/** FR-38: specific, general, unsupported and not enough evidence each read differently. */
@Composable
fun Result(state: InterpretUiState) {
    val result = state.result ?: return
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    @Composable
    fun Chip(text: String, fill: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color) =
        Text(text, style = MaterialTheme.typography.labelSmall, color = ink,
            modifier = Modifier.clip(shapes.tag).background(fill).padding(horizontal = 9.dp, vertical = 4.dp))
    Column(
        Modifier.fillMaxWidth().clip(shapes.card).background(colors.surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (result.status) {
            InterpretStatus.IDENTIFIED -> {
                val label = state.label ?: return@Column
                Chip(stringResource(R.string.interpret_shop_type), colors.accentSoft, colors.accentInk)
                Text(
                    label.category,
                    Modifier.testTag("interpret-category").padding(top = 2.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.displayMedium, color = colors.ink,
                )
                Text(label.description, Modifier.testTag("interpret-description"), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                if (result.level == DescriptionLevel.GENERAL)
                    Text(stringResource(R.string.interpret_general_note), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = colors.border)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(SignIcons.spark, null, tint = colors.faint, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                    Text(stringResource(R.string.interpret_typical_note), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
                if (label.fallback) Text(stringResource(R.string.interpret_fallback), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            InterpretStatus.UNSUPPORTED -> {
                Chip(stringResource(R.string.interpret_unsupported_chip), colors.reviewSoft, colors.reviewInk)
                Text(
                    stringResource(R.string.interpret_unsupported_title),
                    Modifier.testTag("interpret-unsupported").semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineSmall, color = colors.ink,
                )
                Text(stringResource(R.string.interpret_unsupported_body, state.categories.joinToString(", ")),
                    style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            }
            InterpretStatus.INSUFFICIENT -> {
                Chip(stringResource(R.string.interpret_insufficient_chip), colors.streakBg, colors.streakInk)
                Text(
                    stringResource(R.string.interpret_insufficient_title),
                    Modifier.testTag("interpret-insufficient").semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineSmall, color = colors.ink,
                )
                Text(stringResource(R.string.interpret_insufficient_body), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            }
        }
    }
}

private fun errorText(code: MissionError) =
    when (code) {
        MissionError.OFFLINE -> R.string.mission_offline
        MissionError.ACCESS_REQUIRED -> R.string.mission_access_required
        MissionError.ACCESS_EXPIRED -> R.string.mission_expired
        MissionError.RATE_LIMITED,
        MissionError.IN_PROGRESS -> R.string.mission_limited
        MissionError.INVALID_PHOTO -> R.string.mission_invalid_photo
        MissionError.CAMERA_UNAVAILABLE -> R.string.mission_camera_unavailable
        MissionError.INVALID_RESPONSE,
        MissionError.VERSION_MISMATCH,
        MissionError.UNRECOVERABLE -> R.string.interpret_take_new_photo
        else -> R.string.interpret_failed
    }
