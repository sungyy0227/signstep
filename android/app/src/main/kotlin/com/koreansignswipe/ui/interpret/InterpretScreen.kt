package com.koreansignswipe.ui.interpret

import com.koreansignswipe.ui.components.ConfirmSheet
import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.ui.guidance.FeatureGuideTrigger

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
import androidx.compose.ui.text.intl.LocaleList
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
 * SC-18: photograph a Korean sign with a bit of its surroundings, then read what it means (FR-52/53). The photo stays
 * at the top through preview, analysis and result; the result reads as the sign's Korean text, its meaning in the
 * language it was asked in, the key words and the context. Only the main action sits in the fixed bottom bar.
 */
@Composable
fun InterpretScreen(onHome: () -> Unit, viewModel: InterpretViewModel = hiltViewModel()) {
    FeatureGuideTrigger(FeatureGuide.INTERPRET)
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
        ) { ScanCreditChip(viewModel.scan,enabled=!state.busy); if (!state.accessBundled) IconAction(SignIcons.settings, stringResource(R.string.mission_access), { accessOpen = true }, enabled = !state.busy) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 4.dp, bottom = 12.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val preview = state.preview
            if (preview == null) Start()
            else if (state.stage == InterpretStage.RESULT) ShopPhoto(preview, 240.dp, crop = true)
            else ShopPhoto(preview, 300.dp)
            when (state.stage) {
                InterpretStage.UPLOADING -> Analyzing()
                InterpretStage.RESULT -> Result(state, viewModel::retrySave)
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
        }
        BottomBar(state, viewModel, onSetUp = { accessOpen = true })
    }
    ScanCreditDialogs(viewModel.scan,viewModel::resumeAfterReward)
    if (state.askConsent)
        ConfirmSheet(
            SignIcons.camera, SignSwipeTheme.colors.interpretHue, stringResource(R.string.interpret_title),
            stringResource(R.string.interpret_consent_title), stringResource(R.string.interpret_consent_body),
            stringResource(R.string.mission_continue), { viewModel.consent(true) },
            stringResource(R.string.mission_cancel), { viewModel.consent(false) },
        )
    if (state.confirmLeave)
        ConfirmSheet(
            SignIcons.back, SignSwipeTheme.colors.interpretHue, stringResource(R.string.interpret_title),
            stringResource(R.string.interpret_leave_title), stringResource(R.string.interpret_leave_body),
            stringResource(R.string.interpret_leave), {
                viewModel.leave()
                onHome()
            },
            stringResource(R.string.mission_cancel), viewModel::cancelLeave, danger = true,
        )
    if (accessOpen && !state.accessBundled) AccessDialog(onSave = viewModel::saveAccess, onClear = viewModel::clearAccess, onDismiss = { accessOpen = false })
}

/** One fixed action area: the next step for the current stage, under the demo access line while none is saved. */
@Composable
private fun BottomBar(state: InterpretUiState, viewModel: InterpretViewModel, onSetUp: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 10.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!state.accessReady && !state.accessBundled && state.stage != InterpretStage.RESULT) AccessNeeded(onSetUp)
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
                        if (state.result?.status == SignReadStatus.READ) R.string.interpret_take_another else R.string.mission_retake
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

/**
 * Before the first photo: what this gives, one good example photo with a small result under it (the sign, its
 * meaning, two words and the context, in the interpreter's mint), and the three capture rules as tiles.
 */
@Composable
private fun Start() {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.interpret_start_title),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
            color = colors.ink)
        Text(stringResource(R.string.interpret_start_body), Modifier.testTag("interpret-start-body"),
            style = MaterialTheme.typography.bodyLarge, color = colors.text2)
    }
    Column(Modifier.fillMaxWidth().clip(shapes.card)) {
        Box(Modifier.fillMaxWidth().height(168.dp).background(colors.surface)) {
            // The sign sits at the top of this photo, so the shorter frame keeps the top and trims the street.
            SceneImage(AssetId("g02"), stringResource(R.string.interpret_example_description), Modifier.matchParentSize(),
                alignment = Alignment.TopCenter)
            Row(
                Modifier.padding(12.dp).clip(shapes.tag).background(colors.raised).padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(SignIcons.check, null, tint = colors.knownInk, modifier = Modifier.size(12.dp))
                Text(stringResource(R.string.interpret_example), style = MaterialTheme.typography.labelSmall, color = colors.ink)
            }
        }
        ExampleResult()
    }
    CaptureTipTiles()
}

/** The example photo's result, fixed text in the app's languages: what a read sign shows, in brief. */
@Composable
private fun ExampleResult() {
    val colors = SignSwipeTheme.colors
    val hue = colors.interpretHue
    Column(
        Modifier.fillMaxWidth().background(hue.soft).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("빵집", style = MaterialTheme.typography.headlineSmall.copy(localeList = LocaleList("ko")), color = colors.ink)
            Text(stringResource(R.string.interpret_example_meaning), style = MaterialTheme.typography.bodyMedium, color = hue.ink)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("빵" to R.string.interpret_example_bread, "집" to R.string.interpret_example_shop).forEach { (korean, meaning) ->
                Row(
                    Modifier.clip(SignSwipeTheme.shapes.tag).background(colors.raised.copy(alpha = 0.8f)).padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(korean, style = MaterialTheme.typography.labelMedium.copy(localeList = LocaleList("ko")), color = colors.ink)
                    Text(stringResource(meaning), style = MaterialTheme.typography.bodySmall, color = colors.text2)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(SignIcons.eye, null, tint = colors.text2, modifier = Modifier.size(15.dp))
            Text(stringResource(R.string.interpret_example_context), style = MaterialTheme.typography.bodySmall, color = colors.text2)
        }
    }
}

/** The three capture rules as equal tiles, the same shape as a mission's steps. */
@Composable
private fun CaptureTipTiles() {
    val colors = SignSwipeTheme.colors
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            SignIcons.flag to R.string.interpret_tip_one_shop,
            SignIcons.eye to R.string.interpret_tip_sign,
            SignIcons.store to R.string.interpret_tip_storefront,
        ).forEach { (icon, tip) ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(SignSwipeTheme.shapes.notice).background(colors.surface)
                    .padding(horizontal = 6.dp, vertical = 12.dp).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, null, tint = colors.ink, modifier = Modifier.size(22.dp))
                Text(stringResource(tip), style = MaterialTheme.typography.labelMedium, color = colors.text2, textAlign = TextAlign.Center)
            }
        }
    }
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

/**
 * The normalised photo at its own shape, no taller than [maxHeight], so a landscape shot shows no grey bars. A photo
 * taller than that is fitted on the grey backdrop while it is being checked, and [crop]ped to fill once read.
 */
@Composable
internal fun ShopPhoto(bytes: ByteArray, maxHeight: Dp, crop: Boolean = false) {
    val bitmap = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() } ?: return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val ratio = maxOf(bitmap.width.toFloat() / bitmap.height, maxWidth / maxHeight)
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(SignSwipeTheme.shapes.card).background(SignSwipeTheme.colors.back)) {
            Image(bitmap, stringResource(R.string.mission_preview), Modifier.fillMaxSize(),
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
        }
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

/** FR-52/53: a read sign, an unreadable photo and a photo without Korean each read differently. */
@Composable
fun Result(state: InterpretUiState, onRetrySave: () -> Unit) {
    val result = state.result ?: return
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (result.status) {
            SignReadStatus.READ -> {
                SignMeaning(result, state.appLanguage, live = true)
                when (state.saved) {
                    SaveState.SAVED -> Note(SignIcons.check, stringResource(R.string.interpret_saved), Modifier.testTag("interpret-saved"))
                    SaveState.FAILED ->
                        ErrorNotice(stringResource(R.string.interpret_save_failed), Modifier.testTag("interpret-save-failed")) {
                            TextAction(stringResource(R.string.interpret_save_retry), onRetrySave, color = colors.errorInk)
                        }
                    SaveState.NONE -> Unit
                }
            }
            SignReadStatus.UNREADABLE, SignReadStatus.NO_KOREAN -> {
                val unreadable = result.status == SignReadStatus.UNREADABLE
                StatusIcon(SignIcons.eye, colors.streakBg, colors.streak)
                Text(
                    stringResource(if (unreadable) R.string.interpret_insufficient_title else R.string.interpret_no_korean_title),
                    Modifier.testTag(if (unreadable) "interpret-unreadable" else "interpret-no-korean")
                        .semantics { heading(); liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineSmall, color = colors.ink,
                )
                Text(
                    stringResource(if (unreadable) R.string.interpret_insufficient_body else R.string.interpret_no_korean_body),
                    style = MaterialTheme.typography.bodyMedium, color = colors.text2,
                )
                Spacer(Modifier.height(2.dp))
                CaptureTips()
            }
        }
    }
}

/**
 * A read sign, shared by the result and a saved sign (FR-56): the Korean text as the title, its meaning, the key
 * words (names marked, not translated), the context, then the notes. The words are shown as written; when they were
 * written in another language than the app's, that is said (FR-57). [live] announces the title.
 */
@Composable
internal fun SignMeaning(sign: SignInterpretation, appLanguage: String, live: Boolean) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    val hue = colors.interpretHue
    // A clear summary first; the Korean text leads instead of a generic category badge.
    Column(
        Modifier.fillMaxWidth().clip(shapes.card).background(hue.soft).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            sign.koreanText,
            Modifier.testTag("interpret-korean").semantics { heading(); if (live) liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.headlineMedium, color = colors.ink,
        )
        Text(
            sign.meaning, Modifier.testTag("interpret-meaning"),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 27.sp), color = hue.ink,
        )
    }
    Text(stringResource(R.string.interpret_terms), Modifier.padding(top = 12.dp, bottom = 2.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall, color = colors.ink)
    sign.terms.forEach { term ->
        Column(
            Modifier.fillMaxWidth().clip(shapes.notice).background(colors.surface).padding(16.dp)
                .testTag("interpret-term").semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(term.korean, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                if (term.isName)
                    Text(stringResource(R.string.interpret_name), style = MaterialTheme.typography.labelSmall, color = hue.ink,
                        modifier = Modifier.padding(top = 3.dp).clip(shapes.pill).background(colors.raised)
                            .padding(horizontal = 8.dp, vertical = 3.dp))
            }
            Text(term.explanation, style = MaterialTheme.typography.bodyMedium, color = colors.text2)
        }
    }
    if (sign.context.isNotBlank()) {
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp).clip(shapes.notice).background(colors.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(SignIcons.eye, null, tint = colors.muted, modifier = Modifier.size(17.dp))
                Text(stringResource(R.string.interpret_context), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.labelLarge, color = colors.text2)
            }
            Text(sign.context, Modifier.testTag("interpret-context"), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
        }
    }
    HorizontalDivider(Modifier.padding(top = 6.dp), color = colors.lineSoft)
    Note(SignIcons.spark, stringResource(R.string.interpret_ai_note))
    if (sign.language != appLanguage)
        Note(null, stringResource(R.string.sign_interpreted_in, languageName(sign.language)), Modifier.testTag("interpret-language"))
}

/** Each language in its own name, so it reads the same in every app language. */
internal fun languageName(tag: String): String =
    when (tag) {
        "ja" -> "日本語"
        "zh-CN" -> "简体中文"
        "zh-TW" -> "繁體中文"
        else -> "English"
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
