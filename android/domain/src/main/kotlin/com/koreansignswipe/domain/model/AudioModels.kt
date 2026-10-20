package com.koreansignswipe.domain.model

/** One local Korean clip of one voice. Never substituted by the other voice. */
data class AudioAssetRef(val voiceId: VoiceId, val cardId: CardId, val assetId: AssetId)

sealed interface AudioAvailability {
    data class Available(val asset: AudioAssetRef) : AudioAvailability
    data object Missing : AudioAvailability
    data object Invalid : AudioAvailability
}

enum class PlaybackFailure { MISSING, DECODE, IO }

/** Events of an older [requestId] must not change the current state. */
sealed interface PlaybackState {
    data object Idle : PlaybackState
    data class Loading(val voiceId: VoiceId, val cardId: CardId, val requestId: String) : PlaybackState
    data class Playing(val voiceId: VoiceId, val cardId: CardId, val requestId: String) : PlaybackState
    data class Failed(
        val voiceId: VoiceId,
        val cardId: CardId,
        val requestId: String,
        val reason: PlaybackFailure,
    ) : PlaybackState
}

enum class StopReason {
    USER,
    CLASSIFIED,
    ANSWER_ACKNOWLEDGED,
    UNDO,
    SKIPPED,
    NAVIGATION,
    PHOTO_EXPANDED,
    VOICE_CHANGED,
    LANGUAGE_CHANGED,
    BACKGROUND,
    FOCUS_LOST,
    NOISY,
}
