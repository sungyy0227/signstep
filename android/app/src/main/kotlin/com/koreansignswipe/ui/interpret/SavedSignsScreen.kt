package com.koreansignswipe.ui.interpret

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.SavedSign
import com.koreansignswipe.ui.components.*
import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.Overlay
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** FR-56 My words › Saved Signs: each saved sign as its photo, Korean text, short meaning and date, or an empty state. */
@Composable
fun SavedSignsList(viewModel: SavedSignsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    when {
        state.loading -> Unit
        state.signs.isEmpty() -> EmptySigns(viewModel::readSign)
        else -> LazyColumn(
            Modifier.fillMaxSize().testTag("saved-signs"),
            contentPadding = PaddingValues(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 8.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.signs, key = { it.interpretation.requestId }) { sign -> SignCard(sign, viewModel) }
            item { DeviceOnlyNote() }
        }
    }
}

@Composable
private fun SignCard(sign: SavedSign, viewModel: SavedSignsViewModel) {
    val colors = SignSwipeTheme.colors
    val i = sign.interpretation
    val thumbnail = rememberPhoto(i.requestId, 256, viewModel)
    Row(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface)
            .clickable(role = Role.Button) { viewModel.open(i.requestId) }.padding(10.dp).testTag("saved-sign"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(72.dp).clip(SignSwipeTheme.shapes.notice).background(colors.back), contentAlignment = Alignment.Center) {
            val bitmap = thumbnail.value
            if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else if (thumbnail.missing) Icon(SignIcons.camera, null, tint = colors.faint, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(i.koreanText, style = MaterialTheme.typography.titleMedium, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(i.meaning, style = MaterialTheme.typography.bodySmall, color = colors.text2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(savedDate(sign.savedAtMs), style = MaterialTheme.typography.labelSmall, color = colors.muted)
        }
        Icon(SignIcons.chev, null, tint = colors.faint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun EmptySigns(onRead: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp).testTag("saved-signs-empty"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(56.dp).clip(SignSwipeTheme.shapes.round).background(colors.interpretHue.soft), contentAlignment = Alignment.Center) {
            Icon(SignIcons.store, contentDescription = null, tint = colors.interpretHue.ink, modifier = Modifier.size(24.dp))
        }
        Text(stringResource(R.string.signs_empty_title), style = MaterialTheme.typography.titleMedium, color = colors.ink, textAlign = TextAlign.Center)
        Text(stringResource(R.string.signs_empty_body), style = MaterialTheme.typography.bodySmall, color = colors.muted, textAlign = TextAlign.Center)
        PillButton(stringResource(R.string.signs_empty_action), onRead, modifier = Modifier.padding(top = 10.dp).heightIn(min = 48.dp), icon = SignIcons.camera)
        DeviceOnlyNote()
    }
}

/** FR-58: the records live only here; uninstalling removes them. */
@Composable
private fun DeviceOnlyNote() =
    Note(null, stringResource(R.string.signs_device_only), Modifier.fillMaxWidth().padding(top = 6.dp).testTag("signs-device-only"))

/**
 * One saved sign, read like the live result from what was stored (FR-55): the photo, then the Korean text, meaning,
 * key words and context in the language they were written in. Nothing here calls the interpreter.
 */
@Composable
fun SignDetailScreen(requestId: String, onBack: () -> Unit, viewModel: SavedSignsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    PolicyBackHandler(AppNavigationState(Route.SignDetail(requestId), if (confirmDelete) Overlay.DIALOG else Overlay.NONE)) {
        if (confirmDelete) confirmDelete = false else onBack()
    }
    val sign = state.signs.firstOrNull { it.interpretation.requestId == requestId }
    // Deleted elsewhere: there is nothing left to show here.
    LaunchedEffect(state.loading, sign) { if (!state.loading && sign == null) onBack() }
    Column(Modifier.fillMaxSize().background(colors.bg).testTag("sign-detail")) {
        AppBar(stringResource(R.string.sign_detail_title), leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), onBack) }) {
            IconAction(SignIcons.trash, stringResource(R.string.sign_delete), { confirmDelete = true }, enabled = sign != null)
        }
        if (sign == null) return@Column
        val photo = rememberPhoto(requestId, 0, viewModel)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 4.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            photo.bytes?.let { ShopPhoto(it, 260.dp) }
            if (photo.missing) Note(SignIcons.camera, stringResource(R.string.sign_photo_missing), Modifier.testTag("sign-photo-missing"))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SignMeaning(sign.interpretation, state.appLanguage, live = false)
                Text(stringResource(R.string.sign_saved_at, savedDate(sign.savedAtMs)), style = MaterialTheme.typography.bodySmall,
                    color = colors.faint, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    if (confirmDelete)
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.sign_delete_title)) },
            text = { Text(stringResource(R.string.sign_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(requestId)
                    onBack()
                }) { Text(stringResource(R.string.sign_delete), color = colors.errorInk) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.mission_cancel)) } },
        )
}

/** Date (and time) in the app's language. */
@Composable
private fun savedDate(ms: Long): String {
    val context = LocalContext.current
    return remember(ms, context) {
        DateUtils.formatDateTime(context, ms, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
    }
}

/** A saved photo as read from disk; [missing] once the read finished without a photo (FR-54, AC-60). */
private class SavedPhoto(val bytes: ByteArray? = null, val value: ImageBitmap? = null, val missing: Boolean = false)

/** A saved photo, decoded down to about [size] px on its long side (0 keeps the bytes only), off the main thread. */
@Composable
private fun rememberPhoto(requestId: String, size: Int, viewModel: SavedSignsViewModel): SavedPhoto {
    val photo by produceState(SavedPhoto(), requestId) {
        val bytes = viewModel.photo(requestId)
        if (bytes == null) {
            value = SavedPhoto(missing = true)
            return@produceState
        }
        if (size == 0) {
            value = SavedPhoto(bytes)
            return@produceState
        }
        val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }
        value = SavedPhoto(bytes, bitmap, missing = bitmap == null)
    }
    return photo
}
