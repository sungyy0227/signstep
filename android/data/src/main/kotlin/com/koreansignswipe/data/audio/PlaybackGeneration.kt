package com.koreansignswipe.data.audio

import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.PlaybackFailure
import com.koreansignswipe.domain.model.PlaybackState

/**
 * Playback state with a request generation: a new start or a stop makes every older request id stale, so
 * a late "ready", "ended" or "error" from the player can never bring back a clip the learner cancelled or
 * replaced (AUD-08/09). Not thread-safe; the player adapter calls it on the main thread only.
 */
class PlaybackGeneration {
    var state: PlaybackState = PlaybackState.Idle
        private set

    private var current: AudioAssetRef? = null
    private var currentId: String? = null

    fun start(asset: AudioAssetRef, requestId: String) {
        current = asset
        currentId = requestId
        state = PlaybackState.Loading(asset.voiceId, asset.cardId, requestId)
    }

    fun ready(requestId: String) = whenCurrent(requestId) { asset -> PlaybackState.Playing(asset.voiceId, asset.cardId, requestId) }

    fun ended(requestId: String) {
        if (isCurrent(requestId)) stop()
    }

    fun failed(requestId: String, reason: PlaybackFailure) =
        whenCurrent(requestId) { asset -> PlaybackState.Failed(asset.voiceId, asset.cardId, requestId, reason) }

    fun stop() {
        current = null
        currentId = null
        state = PlaybackState.Idle
    }

    fun isCurrent(requestId: String): Boolean = requestId == currentId

    private inline fun whenCurrent(requestId: String, next: (AudioAssetRef) -> PlaybackState) {
        val asset = current ?: return
        if (isCurrent(requestId)) state = next(asset)
    }
}
