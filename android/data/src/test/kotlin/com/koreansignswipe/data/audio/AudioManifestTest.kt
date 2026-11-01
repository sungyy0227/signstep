package com.koreansignswipe.data.audio

import com.koreansignswipe.data.catalog.AssetSource
import com.koreansignswipe.data.catalog.BundledCatalogAdapter
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.VoiceId
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Thirty unique Korean WAVs, shared by both legacy preference aliases (AUD-07, ER-08). */
class AudioManifestTest {
    private val androidRoot = File(requireNotNull(System.getProperty("androidProjectRoot")))
    private val repoRoot = androidRoot.parentFile
    private val assetsDir = File(androidRoot, "data/src/main/assets")
    private val bundled = AssetSource { path -> File(assetsDir, path).takeIf { it.isFile }?.inputStream() }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun availability(source: AssetSource, voice: VoiceId, card: String) =
        runBlocking { BundledCatalogAdapter(source, Dispatchers.Unconfined).availableAudio(voice, CardId(card)) }

    @Test fun thirtyKoreanRecordingsAreSharedByNormalAndSlow() {
        val cards = JSONObject(File(assetsDir, "catalog/cards.json").readText()).getJSONArray("cards")
        assertEquals(30, cards.length())
        assertEquals(30, File(assetsDir, "audio/korean").listFiles()!!.count { it.extension == "wav" })
        assertTrue("the obsolete second voice is not packaged", !File(assetsDir, "audio/typecast").exists())
        repeat(cards.length()) { index ->
            val id = cards.getJSONObject(index).getString("id")
            assertEquals(AudioAvailability.Available(AudioAssetRef(VoiceId.TYPECAST, CardId(id), AssetId("korean/${id}.wav"))),
                availability(bundled, VoiceId.TYPECAST, id))
            assertEquals(AudioAvailability.Available(AudioAssetRef(VoiceId.GEMINI, CardId(id), AssetId("korean/${id}.wav"))),
                availability(bundled, VoiceId.GEMINI, id))
            assertEquals(sha256(File(repoRoot, "assets/audio/korean/${id}.wav").readBytes()),
                sha256(File(assetsDir, "audio/korean/${id}.wav").readBytes()))
        }
        val manifest = JSONObject(File(assetsDir, "audio/manifest.json").readText()).getJSONObject("voices")
        assertEquals(setOf("korean"), manifest.keys().asSequence().toSet())
        assertEquals("ko-kr-concierge-5", manifest.getJSONObject("korean").getString("voice_name"))
        assertEquals("the Korean text of each clip is the card's", "커피", manifest.getJSONObject("korean").getJSONObject("cards").getJSONObject("g01").getString("text"))
    }

    @Test fun missingSharedClipIsUnavailableAtBothSpeeds() { // AUD-07, ER-08
        val withoutShared = AssetSource { path -> if (path == "audio/korean/g05.wav") null else bundled.open(path) }
        assertEquals(AudioAvailability.Missing, availability(withoutShared, VoiceId.GEMINI, "g05"))
        assertEquals(AudioAvailability.Missing, availability(withoutShared, VoiceId.TYPECAST, "g05"))
        assertEquals(AudioAvailability.Missing, availability(bundled, VoiceId("other"), "g05"))
        assertEquals(AudioAvailability.Missing, availability(bundled, VoiceId.TYPECAST, "g99"))
    }

    @Test fun damagedClipIsInvalid() { // AUD-07
        val bytes = File(assetsDir, "audio/korean/g03.wav").readBytes()
        val truncated = AssetSource { path -> if (path == "audio/korean/g03.wav") bytes.copyOf(bytes.size / 2).inputStream() else bundled.open(path) }
        assertEquals(AudioAvailability.Invalid, availability(truncated, VoiceId.TYPECAST, "g03"))
        val invalidBytes = bytes.copyOf().apply { this[0] = 0 }
        val notWave = AssetSource { path -> if (path == "audio/korean/g03.wav") invalidBytes.inputStream() else bundled.open(path) }
        assertEquals(AudioAvailability.Invalid, availability(notWave, VoiceId.GEMINI, "g03"))
        val manifest = JSONObject(File(assetsDir, "audio/manifest.json").readText())
        manifest.getJSONObject("voices").getJSONObject("korean").getJSONObject("cards").getJSONObject("g04").put("text", "만두")
        val wrongText = AssetSource { path -> if (path == "audio/manifest.json") manifest.toString().byteInputStream() else bundled.open(path) }
        assertEquals("a clip of another word is not this card's", AudioAvailability.Invalid, availability(wrongText, VoiceId.GEMINI, "g04"))
    }
}
