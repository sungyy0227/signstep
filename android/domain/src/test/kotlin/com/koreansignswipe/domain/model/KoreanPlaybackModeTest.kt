package com.koreansignswipe.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class KoreanPlaybackModeTest {
    @Test fun storedPreferencesKeepTheirKeysAndSelectPlaybackSpeed() {
        assertEquals(VoiceId.NORMAL, VoiceId.orDefault("typecast"))
        assertEquals(VoiceId.SLOW, VoiceId.orDefault("gemini"))
        assertEquals(KoreanPlaybackMode.NORMAL, VoiceId.orDefault("typecast").playbackMode)
        assertEquals(KoreanPlaybackMode.SLOW, VoiceId.orDefault("gemini").playbackMode)
        assertEquals(VoiceId.NORMAL, VoiceId.orDefault("unknown"))
    }

    @Test fun slowUsesEightyPercentSpeedWithoutLoweringPitch() {
        assertEquals(1f, VoiceId.NORMAL.playbackMode.speed, 0f)
        assertEquals(0.8f, VoiceId.SLOW.playbackMode.speed, 0f)
        assertEquals(1f, VoiceId.NORMAL.playbackMode.pitch, 0f)
        assertEquals(1f, VoiceId.SLOW.playbackMode.pitch, 0f)
    }
}
