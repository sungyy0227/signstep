package com.koreansignswipe.ui.mission

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.platform.mission.MissionCameraAccess
import com.koreansignswipe.ui.components.PillButton

@Composable
fun MissionScreen(onHome: () -> Unit, viewModel: MissionViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val camera = remember(context) { MissionCameraAccess(context) }
    val launcher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.TakePicture(),
            viewModel::cameraResult,
        )
    var accessOpen by rememberSaveable { mutableStateOf(false) }
    var token by remember { mutableStateOf("") }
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
    Column(
        Modifier.fillMaxSize()
            .testTag("field-missions")
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TextButton(onClick = back) { Text(stringResource(R.string.mission_back)) }
        Text(
            stringResource(R.string.mission_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(stringResource(R.string.mission_online), style = MaterialTheme.typography.bodyMedium)
        if (state.stage == MissionStage.LIST) MissionListScreen(state.missions, viewModel::select)
        else {
            Text(state.selected?.prompt.orEmpty(), style = MaterialTheme.typography.titleLarge)
            if (state.stage == MissionStage.RESULT)
                MissionResultScreen(
                    state,
                    viewModel::retrySave,
                    viewModel::takePhoto,
                    viewModel::leave,
                )
            else MissionCaptureScreen(state, viewModel::takePhoto, viewModel::submit)
            state.error?.let { error ->
                Text(
                    stringResource(errorText(error.code)),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
                if (
                    error.code != MissionError.SAVE_FAILED && state.preview != null && !state.busy
                ) {
                    if (state.retrySeconds > 0)
                        Text(stringResource(R.string.mission_wait, state.retrySeconds))
                    if (error.retryable)
                        PillButton(
                            stringResource(R.string.mission_retry),
                            viewModel::retry,
                            enabled = state.retrySeconds == 0,
                        )
                    else if (
                        error.code !in
                            setOf(MissionError.ACCESS_REQUIRED, MissionError.ACCESS_EXPIRED)
                    ) {
                        Text(stringResource(R.string.mission_new_attempt_hint))
                        PillButton(
                            stringResource(R.string.mission_new_attempt),
                            viewModel::newAttempt,
                            enabled = state.retrySeconds == 0,
                        )
                    }
                }
            }
        }
        TextButton(onClick = { accessOpen = true }, enabled = !state.busy) {
            Text(stringResource(R.string.mission_access))
        }
        if (state.accessReady) Text(stringResource(R.string.mission_access_ready))
    }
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
        AlertDialog(
            onDismissRequest = {
                accessOpen = false
                token = ""
            },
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
                            viewModel.clearAccess()
                            token = ""
                            accessOpen = false
                        }
                    ) {
                        Text(stringResource(R.string.mission_delete_access))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveAccess(token)
                        token = ""
                        accessOpen = false
                    },
                    enabled = token.isNotBlank(),
                ) {
                    Text(stringResource(R.string.mission_save_access))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        token = ""
                        accessOpen = false
                    }
                ) {
                    Text(stringResource(R.string.mission_cancel))
                }
            },
        )
}

@Composable
fun MissionListScreen(missions: List<FieldMission>, onSelect: (String) -> Unit) {
    if (missions.isEmpty()) Text(stringResource(R.string.mission_empty))
    missions.forEach { mission ->
        OutlinedButton(
            onClick = { onSelect(mission.id) },
            modifier = Modifier.fillMaxWidth().testTag("mission-${mission.id}"),
        ) {
            Text(mission.prompt, Modifier.padding(vertical = 10.dp))
        }
    }
}

@Composable
fun MissionCaptureScreen(state: MissionUiState, onCapture: () -> Unit, onSubmit: () -> Unit) {
    Text(stringResource(R.string.mission_capture_hint))
    state.preview?.let { bytes ->
        val bitmap =
            remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
        if (bitmap != null)
            Image(
                bitmap,
                stringResource(R.string.mission_preview),
                Modifier.fillMaxWidth().height(220.dp),
                contentScale = ContentScale.Fit,
            )
    }
    if (state.busy)
        Text(
            stringResource(R.string.mission_checking),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    PillButton(
        stringResource(
            if (state.preview == null) R.string.mission_take_photo else R.string.mission_retake
        ),
        onCapture,
        enabled = !state.busy,
    )
    if (state.preview != null)
        PillButton(
            stringResource(R.string.mission_submit),
            onSubmit,
            Modifier.testTag("mission-submit"),
            enabled = !state.busy && state.retrySeconds == 0 && state.error == null,
        )
}

@Composable
fun MissionResultScreen(
    state: MissionUiState,
    onSave: () -> Unit,
    onRetake: () -> Unit,
    onList: () -> Unit,
) {
    val result = state.result ?: return
    val title =
        when (result.verdict) {
            MissionVerdict.MATCH -> R.string.mission_correct
            MissionVerdict.NO_MATCH -> R.string.mission_wrong
            MissionVerdict.INSUFFICIENT -> R.string.mission_insufficient
        }
    Text(
        stringResource(title),
        Modifier.testTag("mission-result").semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.headlineSmall,
    )
    if (result.verdict == MissionVerdict.INSUFFICIENT)
        Text(stringResource(R.string.mission_more_evidence))
    else {
        Text(state.selected?.korean.orEmpty(), style = MaterialTheme.typography.headlineMedium)
        Text(state.selected?.meaning.orEmpty())
        if (state.saved) Text(stringResource(R.string.mission_saved))
        else if (state.error?.code == MissionError.SAVE_FAILED)
            PillButton(stringResource(R.string.mission_save_result), onSave, enabled = !state.busy)
    }
    PillButton(
        stringResource(R.string.mission_retake),
        onRetake,
        enabled = !state.busy,
        secondary = true,
    )
    PillButton(
        stringResource(R.string.mission_another),
        onList,
        enabled = !state.busy,
        secondary = true,
    )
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
        MissionError.SAVE_FAILED -> R.string.mission_save_failed
        else -> R.string.mission_check_failed
    }
