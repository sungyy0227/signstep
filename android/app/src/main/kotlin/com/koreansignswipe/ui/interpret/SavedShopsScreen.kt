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
import com.koreansignswipe.domain.model.DescriptionLevel
import com.koreansignswipe.ui.components.*
import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.Overlay
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** FR-42 My words › Shops: each saved shop as its photo, title and category, newest first, or an empty state. */
@Composable
fun SavedShopsList(viewModel: SavedShopsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    when {
        state.loading -> Unit
        state.rows.isEmpty() -> EmptyShops(viewModel::explainShop)
        else -> LazyColumn(
            Modifier.fillMaxSize().testTag("saved-shops"),
            contentPadding = PaddingValues(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 8.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.rows, key = { it.requestId }) { row -> ShopCard(row, viewModel) }
        }
    }
}

@Composable
private fun ShopCard(row: SavedShopRow, viewModel: SavedShopsViewModel) {
    val colors = SignSwipeTheme.colors
    val thumbnail = rememberPhoto(row.requestId, 256, viewModel)
    Row(
        Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface)
            .clickable(role = Role.Button) { viewModel.open(row.requestId) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(72.dp).clip(SignSwipeTheme.shapes.notice).background(colors.back)) {
            thumbnail?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(row.label?.title ?: stringResource(R.string.shop_detail_title), style = MaterialTheme.typography.titleMedium,
                color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                // A general description's title is already the category; say it once.
                listOfNotNull(row.label?.category?.takeIf { row.level == DescriptionLevel.SPECIFIC }, savedDate(row.savedAtMs)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = colors.muted,
            )
        }
        Icon(SignIcons.chev, null, tint = colors.faint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun EmptyShops(onExplain: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(56.dp).clip(SignSwipeTheme.shapes.round).background(colors.interpretHue.soft), contentAlignment = Alignment.Center) {
            Icon(SignIcons.store, contentDescription = null, tint = colors.interpretHue.ink, modifier = Modifier.size(24.dp))
        }
        Text(stringResource(R.string.shops_empty_title), style = MaterialTheme.typography.titleMedium, color = colors.ink, textAlign = TextAlign.Center)
        Text(stringResource(R.string.shops_empty_body), style = MaterialTheme.typography.bodySmall, color = colors.muted, textAlign = TextAlign.Center)
        PillButton(stringResource(R.string.shops_empty_action), onExplain, modifier = Modifier.padding(top = 10.dp).heightIn(min = 48.dp), icon = SignIcons.camera)
    }
}

/** One saved shop, read like the live result: the photo, then its title, category and description. */
@Composable
fun ShopDetailScreen(requestId: String, onBack: () -> Unit, viewModel: SavedShopsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SignSwipeTheme.colors
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    PolicyBackHandler(AppNavigationState(Route.ShopDetail(requestId), if (confirmDelete) Overlay.DIALOG else Overlay.NONE)) {
        if (confirmDelete) confirmDelete = false else onBack()
    }
    val row = state.rows.firstOrNull { it.requestId == requestId }
    // Deleted, or reset elsewhere: there is nothing left to show here.
    LaunchedEffect(state.loading, row) { if (!state.loading && row == null) onBack() }
    Column(Modifier.fillMaxSize().background(colors.bg).testTag("shop-detail")) {
        AppBar(stringResource(R.string.shop_detail_title), leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), onBack) }) {
            IconAction(SignIcons.trash, stringResource(R.string.shop_delete), { confirmDelete = true }, enabled = row != null)
        }
        if (row == null) return@Column
        val photo by produceState<ByteArray?>(null, requestId) { value = viewModel.photo(requestId) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = SignSwipeSizes.screenPadding, end = SignSwipeSizes.screenPadding, top = 4.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            photo?.let { ShopPhoto(it, 260.dp) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val label = row.label
                if (label != null) ShopMeaning(label, row.level, row.categoryId, live = false)
                else Note(SignIcons.eye, stringResource(R.string.shop_unavailable))
                Text(stringResource(R.string.shop_saved_at, savedDate(row.savedAtMs)), style = MaterialTheme.typography.bodySmall,
                    color = colors.faint, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    if (confirmDelete)
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.shop_delete_title)) },
            text = { Text(stringResource(R.string.shop_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(requestId)
                    onBack()
                }) { Text(stringResource(R.string.shop_delete), color = colors.errorInk) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.mission_cancel)) } },
        )
}

/** Date (and time on the same day) in the app's language. */
@Composable
private fun savedDate(ms: Long): String {
    val context = LocalContext.current
    return remember(ms, context) {
        DateUtils.formatDateTime(context, ms, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
    }
}

/** A saved photo decoded down to about [size] px on its long side, off the main thread. */
@Composable
private fun rememberPhoto(requestId: String, size: Int, viewModel: SavedShopsViewModel): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(null, requestId) {
        val bytes = viewModel.photo(requestId) ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }
    }
    return bitmap
}
