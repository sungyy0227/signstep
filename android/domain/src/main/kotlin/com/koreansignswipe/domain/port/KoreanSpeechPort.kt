package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.StopReason
import kotlinx.coroutines.flow.StateFlow

/** At most one active clip. Late events of an older request id are ignored. */
interface KoreanSpeechPort {
    val state: StateFlow<PlaybackState>
    suspend fun play(asset: AudioAssetRef, requestId: String)
    suspend fun stop(reason: StopReason)
}
