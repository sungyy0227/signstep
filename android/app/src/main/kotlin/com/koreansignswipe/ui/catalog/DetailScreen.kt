package com.koreansignswipe.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.ui.speech.ListenControl
import com.koreansignswipe.ui.speech.LocalListen
import com.koreansignswipe.ui.navigation.AppNavigationState
import com.koreansignswipe.ui.navigation.BackDecision
import com.koreansignswipe.ui.navigation.Overlay
import com.koreansignswipe.ui.navigation.PolicyBackHandler
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.components.LevelDots
import com.koreansignswipe.ui.components.SceneImage
import com.koreansignswipe.ui.components.StageChip
import com.koreansignswipe.ui.components.stageName
import com.koreansignswipe.ui.photo.PhotoViewer
import com.koreansignswipe.ui.photo.underPhotoViewer
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** SC-07: photo (tap or Expand opens SC-09), word, memory level, counts, dates and About this scene. Back returns to My words. */
@Composable
fun DetailScreen(cardId: CardId, viewModel: DetailViewModel = hiltViewModel()) {
    LaunchedEffect(cardId) { viewModel.open(cardId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var viewer by rememberSaveable(cardId) { mutableStateOf(false) }
    val listen = LocalListen.current
    PolicyBackHandler(AppNavigationState(Route.Detail(cardId), if (viewer) Overlay.PHOTO else Overlay.NONE)) { decision ->
        if (decision == BackDecision.ClosePhoto) viewer = false else if (decision == BackDecision.Records) viewModel.back()
    }
    val detail = state?.takeIf { it.cardId == cardId }
    val colors = SignSwipeTheme.colors
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().underPhotoViewer(viewer && detail != null)) {
            AppBar(detail?.categoryName.orEmpty(), leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), viewModel::back) }) {
                detail?.let { StageChip(it.stage, it.known, Modifier.padding(end = 12.dp)) }
            }
            if (detail != null) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SignSwipeSizes.screenPadding).padding(top = 8.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Photo(detail) {
                        listen.leave(detail.cardId) // expanding the photo stops the clip (AUD-10)
                        viewer = true
                    }
                    WordPanel(detail)
                    LevelPanel(detail)
                    Stats(listOf(stringResource(R.string.last_studied) to detail.lastStudied,
                        stringResource(R.string.next_review) to detail.nextReview + if (detail.readyToRevisit) "\n" + stringResource(R.string.ready_to_revisit) else ""),
                        highlightSecond = detail.readyToRevisit)
                    Source(detail.source)
                }
            }
        }
        if (viewer && detail != null) PhotoViewer(detail.photo, detail.korean) { viewer = false }
    }
}

@Composable
private fun Photo(detail: DetailUiState, onOpen: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.open_photo)
    Box(Modifier.fillMaxWidth().height(240.dp).clip(SignSwipeTheme.shapes.card).clickable(role = Role.Button, onClick = onOpen)
        .semantics { contentDescription = description }) {
        SceneImage(detail.photo, null, Modifier.matchParentSize())
        val expand = stringResource(R.string.expand_photo)
        Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(40.dp).clip(SignSwipeTheme.shapes.round).background(colors.raised)
            .clickable(onClick = onOpen).semantics { contentDescription = expand; role = Role.Button }, contentAlignment = Alignment.Center) {
            Icon(SignIcons.expand, contentDescription = null, tint = colors.ink, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun WordPanel(detail: DetailUiState) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        detail.location?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted) }
        Text(detail.korean, style = MaterialTheme.typography.displayLarge.copy(localeList = LocaleList("ko")), color = colors.ink)
        Text(detail.meaning ?: stringResource(R.string.explanation_unavailable), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold, color = colors.ink)
        if (detail.isFallback) Text(stringResource(R.string.explanation_english_fallback), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        detail.context?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.text2) }
        ListenControl(detail.cardId, detail.korean, detail.audioAvailable, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun LevelPanel(detail: DetailUiState) {
    val colors = SignSwipeTheme.colors
    Column(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.memory_level), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                Text(stringResource(R.string.memory_level_value, stageName(detail.stage), detail.level), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, color = colors.ink)
            }
            LevelDots(detail.level)
        }
        Stats(listOf(stringResource(R.string.correct_count) to detail.correct.toString(), stringResource(R.string.wrong_count) to detail.wrong.toString()),
            highlightSecond = false, inCard = true)
    }
}

/** `.detail-stats`: two label/value columns with a divider. */
@Composable
private fun Stats(items: List<Pair<String, String>>, highlightSecond: Boolean, inCard: Boolean = false) {
    val colors = SignSwipeTheme.colors
    Row(Modifier.fillMaxWidth().then(if (inCard) Modifier else Modifier.clip(SignSwipeTheme.shapes.card).background(colors.surface).padding(16.dp))) {
        items.forEachIndexed { index, (label, value) ->
            Column(Modifier.weight(1f).padding(start = if (index > 0) 14.dp else 0.dp).semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = if (index == 1 && highlightSecond) colors.reviewInk else colors.ink)
            }
        }
    }
}

/** `<details class="source">`: closed by default, opens to the scene's origin. */
@Composable
private fun Source(source: SceneInfo) {
    val colors = SignSwipeTheme.colors
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.card).background(colors.surface)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) { open = !open }.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.about_scene), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = colors.ink, modifier = Modifier.weight(1f))
            Icon(SignIcons.chev, contentDescription = null, tint = colors.muted, modifier = Modifier.size(18.dp).rotate(if (open) 90f else 0f))
        }
        if (open) {
            Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (source.fictional) Text(stringResource(R.string.scene_fictional), style = MaterialTheme.typography.bodySmall, color = colors.text2)
                source.location?.let { Text(stringResource(R.string.scene_inspired, it), style = MaterialTheme.typography.bodySmall, color = colors.text2) }
                Text(source.modification, style = MaterialTheme.typography.bodySmall, color = colors.text2)
                if (source.fictional) Text(stringResource(R.string.scene_not_listing), style = MaterialTheme.typography.bodySmall, color = colors.text2)
            }
        }
    }
}
