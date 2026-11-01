package com.koreansignswipe.data.audio

import com.koreansignswipe.data.catalog.AssetSource
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.fixtures.FixtureCards
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class SharedKoreAudioTest {
    private val assetsDir = File(requireNotNull(System.getProperty("androidProjectRoot")), "data/src/main/assets")
    private val source = AssetSource { path -> File(assetsDir, path).takeIf { it.isFile }?.inputStream() }

    @Test fun oldVoicePreferencesNowShareOneKoreanRecording() {
        val card = FixtureCards.all.first { it.id.value == "g01" }
        val adapter = AudioManifestAdapter(source)
        val normal = (adapter.availability(VoiceId.TYPECAST, card) as AudioAvailability.Available).asset
        val slow = (adapter.availability(VoiceId.GEMINI, card) as AudioAvailability.Available).asset
        assertEquals("korean/g01.wav", normal.assetId.value)
        assertEquals(normal.assetId, slow.assetId)
        assertEquals(VoiceId.TYPECAST, normal.voiceId)
        assertEquals(VoiceId.GEMINI, slow.voiceId)
    }
}
