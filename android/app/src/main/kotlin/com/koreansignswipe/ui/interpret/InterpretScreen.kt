package com.koreansignswipe.ui.interpret

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.ui.credits.*
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.platform.mission.MissionCameraAccess
import com.koreansignswipe.ui.components.*
import com.koreansignswipe.ui.mission.AccessDialog
import com.koreansignswipe.ui.mission.AccessNeeded
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/**
 * SC-18: photograph a storefront, then read what kind of shop it is (FR-37). The photo stays at the top through
 * preview, analysis and result; the result reads as a title (the described kind of shop), its broad category as a
 * small chip, and the bundled description. Only the main action sits in the fixed bottom bar.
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
        AppBar(
            stringResource(R.string.interpret_title),
            leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), back) },
        ) { ScanCreditChip(viewModel.scan,enabled=!state.busy); IconAction(SignIcons.settings, stringResource(R.string.mission_access), { accessOpen = true }, enabled = !state.busy) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 4.dp, bottom = 12.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val preview = state.preview
            if (preview == null) Start()
            else ShopPhoto(preview, if (state.stage == InterpretStage.RESULT) 220.dp else 300.dp)
            when (state.stage) {
                InterpretStage.UPLOADING -> Analyzing()
                InterpretStage.RESULT -> Result(state)
                else -> Unit
            }
            if(state.notCharged) Text(stringResource(R.string.scan_not_charged),style=MaterialTheme.typography.bodySmall)
            state.error?.let { error ->
                ErrorNotice(
                    stringResource(errorText(error.code)),
                    Modifier.testTag("interpret-error").semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    if (state.retrySeconds > 0)
                        Text(stringResource(R.string.mission_wait, state.retrySeconds), style = MaterialTheme.typography.bodySmall,
                            color = colors.errorInk, modifier = Modifier.padding(top = 8.dp))
                    else if (error.retryable && state.preview != null && !state.busy)
                        TextAction(stringResource(R.string.retry), viewModel::retry, color = colors.errorInk)
                }
            }
            if (!state.accessReady && state.stage != InterpretStage.RESULT)
                AccessNeeded(onSetUp = { accessOpen = true })
        }
        BottomBar(state, viewModel)
    }
    ScanCreditDialogs(viewModel.scan,viewModel::resumeAfterReward)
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

/** One fixed action area: the next step for the current stage, nothing else. */
@Composable
private fun BottomBar(state: InterpretUiState, viewModel: InterpretViewModel) {
    val colors = SignSwipeTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 10.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (state.stage) {
            InterpretStage.PREVIEW ->
                if (state.error == null || state.error.retryable) {
                    PillButton(stringResource(R.string.interpret_submit), viewModel::submit, Modifier.testTag("interpret-submit"),
                        enabled = !state.busy && state.retrySeconds == 0 && state.error == null)
                    TextAction(stringResource(R.string.mission_retake), viewModel::takePhoto, enabled = !state.busy, color = colors.accentInk)
                } else PillButton(stringResource(R.string.mission_retake), viewModel::takePhoto, enabled = !state.busy)
            InterpretStage.UPLOADING ->
                PillButton(stringResource(R.string.mission_cancel), viewModel::leave, secondary = true)
            InterpretStage.RESULT ->
                PillButton(
                    stringResource(
                        if (state.result?.status == InterpretStatus.IDENTIFIED) R.string.interpret_take_another else R.string.mission_retake
                    ),
                    viewModel::takePhoto, enabled = !state.busy, icon = SignIcons.camera,
                )
            InterpretStage.CAPTURE -> {
                PillButton(stringResource(R.string.mission_take_photo), viewModel::takePhoto, enabled = !state.busy, icon = SignIcons.camera)
                Text(stringResource(R.string.mission_online), style = MaterialTheme.typography.bodySmall, color = colors.faint)
            }
        }
    }
}

/** Before the first photo: what this does, one good example, and three short capture rules. */
@Composable
private fun Start() {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.interpret_start_title), style = MaterialTheme.typography.headlineMedium, color = colors.ink)
        Text(stringResource(R.string.interpret_start_body), Modifier.testTag("interpret-start-body"),
            style = MaterialTheme.typography.bodyLarge, color = colors.text2)
    }
    Box(Modifier.fillMaxWidth().height(260.dp).clip(shapes.card).background(colors.surface)) {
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
    CaptureTips()
}

/** The three capture rules, also shown when a photo could not be read. They are guidance, not a diagnosis. */
@Composable
private fun CaptureTips() {
    val colors = SignSwipeTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(R.string.interpret_tip_one_shop, R.string.interpret_tip_sign, R.string.interpret_tip_storefront).forEach { tip ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(20.dp).clip(SignSwipeTheme.shapes.round).background(colors.knownSoft), contentAlignment = Alignment.Center) {
                    Icon(SignIcons.check, null, tint = colors.knownInk, modifier = Modifier.size(12.dp))
                }
                Text(stringResource(tip), style = MaterialTheme.typography.labelMedium, color = colors.ink)
            }
        }
    }
}

/** The normalised photo, uncropped on the grey photo backdrop. */
@Composable
internal fun ShopPhoto(bytes: ByteArray, height: Dp) {
    val bitmap = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() } ?: return
    Box(Modifier.fillMaxWidth().height(height).clip(SignSwipeTheme.shapes.card).background(SignSwipeTheme.colors.back)) {
        Image(bitmap, stringResource(R.string.mission_preview), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

/** While the request runs: real progress only (an indeterminate spinner), no invented steps or percentages. */
@Composable
private fun Analyzing() {
    val colors = SignSwipeTheme.colors
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CircularProgressIndicator(color = colors.accent, trackColor = colors.accentSoft, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.interpret_analyzing), style = MaterialTheme.typography.titleSmall, color = colors.ink)
            Text(stringResource(R.string.interpret_analyzing_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

/** A small tinted disc with one glyph: the visual anchor of the two non-results. */
@Composable
private fun StatusIcon(icon: ImageVector, fill: Color, tint: Color) =
    Box(Modifier.size(48.dp).clip(SignSwipeTheme.shapes.round).background(fill), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }

/** FR-38: specific, general, unsupported and not enough evidence each read differently. */
@Composable
fun Result(state: InterpretUiState) {
    val result = state.result ?: return
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (result.status) {
            InterpretStatus.IDENTIFIED -> {
                val label = state.label ?: return@Column
                ShopMeaning(label, result.level, result.categoryId, live = true)
                if (state.savedToHistory) Note(SignIcons.check, stringResource(R.string.interpret_saved), Modifier.testTag("interpret-saved"))
            }
            InterpretStatus.UNSUPPORTED -> {
                StatusIcon(SignIcons.close, colors.reviewSoft, colors.review)
                Text(
                    stringResource(R.string.interpret_unsupported_title),
                    Modifier.testTag("interpret-unsupported").semantics { heading(); liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineSmall, color = colors.ink,
                )
                Text(stringResource(R.string.interpret_supported_label), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.categories.forEach { name ->
                        Text(name, style = MaterialTheme.typography.labelMedium, color = colors.ink,
                            modifier = Modifier.clip(shapes.pill).background(colors.surface).padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
            }
            InterpretStatus.INSUFFICIENT -> {
                StatusIcon(SignIcons.eye, colors.streakBg, colors.streak)
                Text(
                    stringResource(R.string.interpret_insufficient_title),
                    Modifier.testTag("interpret-insufficient").semantics { heading(); liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineSmall, color = colors.ink,
                )
                Text(stringResource(R.string.interpret_insufficient_body), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
                Spacer(Modifier.height(2.dp))
                CaptureTips()
            }
        }
    }
}

/**
 * An explained shop, shared by the result and a saved shop (FR-42): the broad category as a small chip (context),
 * the title saying what kind of shop it is, the bundled description, then the notes. [live] announces the title.
 */
@Composable
internal fun ShopMeaning(label: ShopLabel, level: DescriptionLevel?, categoryId: String?, live: Boolean) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    val specific = level == DescriptionLevel.SPECIFIC
    val hue = colors.interpretHue
    Row(
        Modifier.clip(shapes.tag).background(hue.soft).padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(shopIcon(categoryId), null, tint = hue.ink, modifier = Modifier.size(16.dp))
        Text(if (specific) label.category else stringResource(R.string.interpret_shop_type), style = MaterialTheme.typography.labelMedium, color = hue.ink)
    }
    Text(
        label.title,
        Modifier.testTag("interpret-category").semantics { heading(); if (live) liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.headlineMedium, color = colors.ink,
    )
    Text(
        label.description, Modifier.testTag("interpret-description"),
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 25.sp), color = colors.ink,
    )
    if (!specific) Note(SignIcons.eye, stringResource(R.string.interpret_general_note))
    HorizontalDivider(Modifier.padding(top = 6.dp), color = colors.lineSoft)
    Note(SignIcons.spark, stringResource(R.string.interpret_typical_note))
    if (label.fallback) Note(null, stringResource(R.string.interpret_fallback))
}

/** The broad category as an icon; the words come from the bundle. */
internal fun shopIcon(categoryId: String?): ImageVector =
    when (categoryId) {
        "RESTAURANT" -> SignIcons.utensils
        "CAFE" -> SignIcons.cup
        "BAKERY" -> SignIcons.bread
        "PHARMACY" -> SignIcons.pill
        "CONVENIENCE_STORE" -> SignIcons.basket
        "BUTCHER" -> SignIcons.meat
        "HANBOK_RENTAL" -> SignIcons.hanbok
        else -> SignIcons.store
    }

/** Secondary information: small, muted, with an optional leading glyph. */
@Composable
internal fun Note(icon: ImageVector?, text: String, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, null, tint = colors.faint, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = colors.muted, textAlign = TextAlign.Start)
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
        MissionError.INVALID_RESPONSE,
        MissionError.VERSION_MISMATCH,
        MissionError.UNRECOVERABLE -> R.string.interpret_take_new_photo
        else -> R.string.interpret_failed
    }
