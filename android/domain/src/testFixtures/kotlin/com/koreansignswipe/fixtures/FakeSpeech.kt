package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.PlaybackFailure
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.port.KoreanSpeechPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Records requests; the test moves the clip along with [ready], [end] and [fail]. */
class FakeSpeech : KoreanSpeechPort {
    private val current = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    override val state: StateFlow<PlaybackState> = current

    val played = mutableListOf<Pair<AudioAssetRef, String>>()
    val stops = mutableListOf<StopReason>()

    override suspend fun play(asset: AudioAssetRef, requestId: String) {
        played += asset to requestId
        current.value = PlaybackState.Loading(asset.voiceId, asset.cardId, requestId)
    }

    override suspend fun stop(reason: StopReason) {
        stops += reason
        current.value = PlaybackState.Idle
    }

    fun ready() {
        val loading = current.value as? PlaybackState.Loading ?: return
        current.value = PlaybackState.Playing(loading.voiceId, loading.cardId, loading.requestId)
    }

    fun end() {
        current.value = PlaybackState.Idle
    }

    fun fail(reason: PlaybackFailure = PlaybackFailure.DECODE) {
        val (asset, id) = played.last()
        current.value = PlaybackState.Failed(asset.voiceId, asset.cardId, id, reason)
    }
}
