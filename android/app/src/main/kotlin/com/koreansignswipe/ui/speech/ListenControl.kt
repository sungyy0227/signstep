package com.koreansignswipe.ui.speech

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/**
 * `.speech-control`: the status on the left, the white Listen button on the right. The button reads
 * [korean] in the selected voice only when tapped; while loading it is Cancel, while playing Stop, after a
 * failure Retry. Leaving the screen stops the clip (AUD-10).
 */
@Composable
fun ListenControl(cardId: CardId, korean: String, available: Boolean, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    val listen = LocalListen.current
    val playback by listen.playback.collectAsStateWithLifecycle()
    val voice by listen.voice.collectAsStateWithLifecycle()
    val status = ListenController.status(playback, cardId, available)
    DisposableEffect(listen, cardId) { onDispose { listen.leave(cardId) } }

    val hint = when (status) {
        ListenStatus.IDLE -> voiceLabel(voice)
        ListenStatus.LOADING -> stringResource(R.string.audio_loading)
        ListenStatus.PLAYING -> stringResource(R.string.audio_playing)
        ListenStatus.FAILED -> stringResource(R.string.audio_failed)
        ListenStatus.UNAVAILABLE -> stringResource(R.string.audio_unavailable)
    }
    val label = stringResource(when (status) {
        ListenStatus.LOADING -> R.string.listen_cancel
        ListenStatus.PLAYING -> R.string.listen_stop
        ListenStatus.FAILED -> R.string.listen_retry
        else -> R.string.listen
    })
    val description = if (status == ListenStatus.LOADING || status == ListenStatus.PLAYING) stringResource(R.string.listen_stop_description)
        else stringResource(R.string.listen_description, korean)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(hint, style = MaterialTheme.typography.bodySmall, color = if (status == ListenStatus.FAILED) colors.errorInk else colors.muted,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        Row(
            Modifier.heightIn(min = 46.dp).alpha(if (available) 1f else 0.4f)
                .shadow(1.dp, SignSwipeTheme.shapes.pill).clip(SignSwipeTheme.shapes.pill).background(colors.raised)
                .clickable(enabled = available, role = Role.Button) { listen.tap(cardId) }
                .padding(start = 14.dp, end = 18.dp).semantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(SignIcons.speaker, contentDescription = null, tint = colors.ink, modifier = Modifier.size(SignSwipeSizes.icon))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = colors.ink)
        }
    }
}

@Composable
private fun voiceLabel(voice: VoiceId): String = when (voice) {
    VoiceId.TYPECAST -> stringResource(R.string.voice_typecast)
    VoiceId.GEMINI -> stringResource(R.string.voice_gemini)
    else -> voice.value
}
