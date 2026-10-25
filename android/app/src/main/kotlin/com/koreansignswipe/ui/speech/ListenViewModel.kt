package com.koreansignswipe.ui.speech

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.application.PlayKorean
import com.koreansignswipe.domain.application.StopKorean
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.KoreanSpeechPort
import com.koreansignswipe.domain.port.PreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What one Listen button shows for its card. */
enum class ListenStatus { IDLE, LOADING, PLAYING, FAILED, UNAVAILABLE }

/** The one shared player as the Listen buttons see it. Nothing plays unless [tap] is called. */
interface ListenController {
    val playback: StateFlow<PlaybackState>
    val voice: StateFlow<VoiceId>

    /** Listen, Cancel, Stop or Retry, depending on what [cardId]'s clip is doing now. */
    fun tap(cardId: CardId)

    /** The button left the screen: its clip stops if it is the one loading, playing or failed. */
    fun leave(cardId: CardId)

    companion object {
        fun status(playback: PlaybackState, cardId: CardId, available: Boolean): ListenStatus = when {
            !available -> ListenStatus.UNAVAILABLE
            playback.cardId != cardId -> ListenStatus.IDLE
            playback is PlaybackState.Loading -> ListenStatus.LOADING
            playback is PlaybackState.Playing -> ListenStatus.PLAYING
            playback is PlaybackState.Failed -> ListenStatus.FAILED
            else -> ListenStatus.IDLE
        }
    }
}

internal val PlaybackState.cardId: CardId?
    get() = when (this) {
        PlaybackState.Idle -> null
        is PlaybackState.Loading -> cardId
        is PlaybackState.Playing -> cardId
        is PlaybackState.Failed -> cardId
    }

/** Screen tests without the app graph: the control shows availability and plays nothing. */
object InertListen : ListenController {
    override val playback: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState.Idle)
    override val voice: StateFlow<VoiceId> = MutableStateFlow(VoiceId.DEFAULT)
    override fun tap(cardId: CardId) = Unit
    override fun leave(cardId: CardId) = Unit
}

val LocalListen = staticCompositionLocalOf<ListenController> { InertListen }

/** One per activity: answer, detail and quiz buttons share the selected voice and the single player (AUD-12). */
@HiltViewModel
class ListenViewModel @Inject constructor(
    speech: KoreanSpeechPort,
    preferences: PreferencesStore,
    private val play: PlayKorean,
    private val stop: StopKorean,
) : ViewModel(), ListenController {
    override val playback: StateFlow<PlaybackState> = speech.state
    override val voice: StateFlow<VoiceId> = preferences.observe()
        .map { (it as? PreferencesResult.Loaded)?.preferences?.selectedVoiceId ?: VoiceId.DEFAULT }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VoiceId.DEFAULT)

    override fun tap(cardId: CardId) {
        val status = ListenController.status(playback.value, cardId, available = true)
        viewModelScope.launch {
            if (status == ListenStatus.LOADING || status == ListenStatus.PLAYING) stop(StopReason.USER)
            else play(voice.value, cardId) // Listen, Listen again from the start, or Retry
        }
    }

    override fun leave(cardId: CardId) {
        if (playback.value.cardId == cardId) viewModelScope.launch { stop(StopReason.NAVIGATION) }
    }
}
