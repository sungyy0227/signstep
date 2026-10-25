package com.koreansignswipe.data.audio

import com.koreansignswipe.data.catalog.AssetSource
import com.koreansignswipe.data.catalog.BundledCatalogAdapter
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.fixtures.FixtureCards
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 40 bundled clips (AUD-07, ER-08): checked against the manifest, never borrowed from the other voice. */
class AudioManifestTest {
    private val androidRoot = File(requireNotNull(System.getProperty("androidProjectRoot")))
    private val repoRoot = androidRoot.parentFile
    private val assetsDir = File(androidRoot, "data/src/main/assets")
    private val bundled = AssetSource { path -> File(assetsDir, path).takeIf { it.isFile }?.inputStream() }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun availability(source: AssetSource, voice: VoiceId, card: String) =
        runBlocking { BundledCatalogAdapter(source, Dispatchers.Unconfined).availableAudio(voice, CardId(card)) }

    @Test fun allFortyClipsAreBundledFromThePrototype() {
        FixtureCards.all.forEach { card ->
            assertEquals(AudioAvailability.Available(AudioAssetRef(VoiceId.TYPECAST, card.id, AssetId("typecast/${card.id}.mp3"))),
                availability(bundled, VoiceId.TYPECAST, card.id.value))
            assertEquals(AudioAvailability.Available(AudioAssetRef(VoiceId.GEMINI, card.id, AssetId("gemini/${card.id}.wav"))),
                availability(bundled, VoiceId.GEMINI, card.id.value))
            assertEquals("same bytes as the prototype's clip", sha256(File(repoRoot, "assets/audio/${card.id}.mp3").readBytes()),
                sha256(File(assetsDir, "audio/typecast/${card.id}.mp3").readBytes()))
            assertEquals(sha256(File(repoRoot, "assets/audio/gemini/${card.id}.wav").readBytes()),
                sha256(File(assetsDir, "audio/gemini/${card.id}.wav").readBytes()))
        }
        val manifest = JSONObject(File(assetsDir, "audio/manifest.json").readText()).getJSONObject("voices")
        assertEquals("부끄", manifest.getJSONObject("typecast").getString("voice_name"))
        assertEquals("Kore", manifest.getJSONObject("gemini").getString("voice_name"))
        assertEquals("the Korean text of each clip is the card's", "커피", manifest.getJSONObject("gemini").getJSONObject("cards").getJSONObject("g01").getString("text"))
    }

    @Test fun missingVoiceClipDoesNotBorrowOtherVoice() { // AUD-07, ER-08
        val withoutKore = AssetSource { path -> if (path == "audio/gemini/g05.wav") null else bundled.open(path) }
        assertEquals(AudioAvailability.Missing, availability(withoutKore, VoiceId.GEMINI, "g05"))
        assertTrue(availability(withoutKore, VoiceId.TYPECAST, "g05") is AudioAvailability.Available)
        assertEquals(AudioAvailability.Missing, availability(bundled, VoiceId("other"), "g05"))
        assertEquals(AudioAvailability.Missing, availability(bundled, VoiceId.TYPECAST, "g99"))
    }

    @Test fun damagedClipIsInvalid() { // AUD-07
        val bytes = File(assetsDir, "audio/typecast/g03.mp3").readBytes()
        val truncated = AssetSource { path -> if (path == "audio/typecast/g03.mp3") bytes.copyOf(bytes.size / 2).inputStream() else bundled.open(path) }
        assertEquals(AudioAvailability.Invalid, availability(truncated, VoiceId.TYPECAST, "g03"))
        val notWave = AssetSource { path -> if (path == "audio/gemini/g03.wav") bytes.inputStream() else bundled.open(path) }
        assertEquals(AudioAvailability.Invalid, availability(notWave, VoiceId.GEMINI, "g03"))
        val manifest = JSONObject(File(assetsDir, "audio/manifest.json").readText())
        manifest.getJSONObject("voices").getJSONObject("gemini").getJSONObject("cards").getJSONObject("g04").put("text", "만두")
        val wrongText = AssetSource { path -> if (path == "audio/manifest.json") manifest.toString().byteInputStream() else bundled.open(path) }
        assertEquals("a clip of another word is not this card's", AudioAvailability.Invalid, availability(wrongText, VoiceId.GEMINI, "g04"))
    }
}
