package com.koreansignswipe.data.audio

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.PlaybackFailure
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.port.KoreanSpeechPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * The one local player (AUD-12): bundled clips from `assets/audio`, never the network. Each media item
 * carries its request id, so a callback of an item that was stopped or replaced is ignored by
 * [PlaybackGeneration] (AUD-08/09). Every Listen starts from the beginning. Losing audio focus or the
 * headphones stops the clip without resuming it later (AUD-11). The player exists only from a Listen until
 * the app is left. All player work runs on the main thread.
 */
class Media3SpeechAdapter(private val context: Context) : KoreanSpeechPort {
    private val machine = PlaybackGeneration()
    private val current = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    override val state: StateFlow<PlaybackState> = current.asStateFlow()

    private var player: ExoPlayer? = null

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val id = requestOfCurrentItem() ?: return
            when (playbackState) {
                Player.STATE_READY -> if (player?.playWhenReady == true) machine.ready(id)
                Player.STATE_ENDED -> machine.ended(id)
            }
            publish()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Focus loss or unplugged headphones pause the player; treat it as a stop with no automatic resume.
            if (!playWhenReady && (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)) {
                halt()
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            // A transient focus loss only suppresses playback and Media3 would resume on regain; stop instead (AUD-11).
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE && requestOfCurrentItem() != null) halt()
        }

        override fun onPlayerError(error: PlaybackException) {
            val id = requestOfCurrentItem() ?: return
            val reason = if (error.errorCode in IO_ERRORS) PlaybackFailure.IO else PlaybackFailure.DECODE
            machine.failed(id, reason)
            publish()
            player?.stop()
        }
    }

    override suspend fun play(asset: AudioAssetRef, requestId: String) = withContext(Dispatchers.Main.immediate) {
        val player = player ?: create().also { player = it }
        machine.start(asset, requestId)
        publish()
        player.stop()
        val mode = asset.voiceId.playbackMode
        player.playbackParameters = PlaybackParameters(mode.speed, mode.pitch)
        player.setMediaItem(MediaItem.Builder().setUri("asset:///audio/${asset.assetId.value}").setMediaId(requestId).build())
        player.seekTo(0)
        player.playWhenReady = true
        player.prepare()
    }

    /** Leaving the app also frees the player and its playback thread (AUD-12); the next Listen builds a new one. */
    override suspend fun stop(reason: StopReason) = withContext(Dispatchers.Main.immediate) {
        if (reason == StopReason.BACKGROUND) releasePlayer() else halt()
    }

    /** Releases the player; the next Listen creates a new one. */
    suspend fun release() = withContext(Dispatchers.Main.immediate) { releasePlayer() }

    private fun releasePlayer() {
        halt()
        player?.release()
        player = null
    }

    /** Test hook: where the current clip is, in ms. */
    suspend fun positionMs(): Long = withContext(Dispatchers.Main.immediate) { player?.currentPosition ?: 0L }

    private fun halt() {
        machine.stop()
        publish()
        player?.stop()
    }

    private fun requestOfCurrentItem(): String? = player?.currentMediaItem?.mediaId?.takeIf { machine.isCurrent(it) }

    private fun publish() {
        current.value = machine.state
    }

    private fun create(): ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
        setHandleAudioBecomingNoisy(true)
        addListener(listener)
    }

    private companion object {
        val IO_ERRORS = 2000..2999
    }
}
