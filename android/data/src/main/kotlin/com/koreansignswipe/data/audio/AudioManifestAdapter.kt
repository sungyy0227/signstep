package com.koreansignswipe.data.audio

import com.koreansignswipe.data.catalog.AssetSource
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.VoiceId
import java.security.MessageDigest
import org.json.JSONException
import org.json.JSONObject

/**
 * `assets/audio/manifest.json` and its 40 clips (Typecast 부끄 MP3, Gemini Kore WAV), copied unchanged
 * from the prototype with their generation records. A clip is Available only when its manifest entry
 * names this card's Korean text and the file has the recorded size, SHA-256 and a matching MP3/WAV
 * header; a missing entry or file is Missing, anything else Invalid. A voice never borrows the other's clip.
 */
class AudioManifestAdapter(private val assets: AssetSource) {
    private val manifest: JSONObject? by lazy {
        try {
            assets.open(MANIFEST)?.use { JSONObject(it.readBytes().toString(Charsets.UTF_8)) }
        } catch (_: JSONException) {
            null
        }
    }
    private val checked = mutableMapOf<Pair<VoiceId, String>, AudioAvailability>()

    /** Blocking I/O; callers run it off the main thread. */
    fun availability(voice: VoiceId, card: Card): AudioAvailability = synchronized(checked) {
        checked.getOrPut(voice to card.id.value) { check(voice, card) }
    }

    private fun check(voice: VoiceId, card: Card): AudioAvailability {
        val format = FORMATS[voice] ?: return AudioAvailability.Missing
        val entry = manifest?.optJSONObject("voices")?.optJSONObject(voice.value)?.optJSONObject("cards")?.optJSONObject(card.id.value)
            ?: return AudioAvailability.Missing
        val file = entry.optString("file").takeIf { it.isNotBlank() } ?: return AudioAvailability.Invalid
        val bytes = assets.open("audio/$file")?.use { it.readBytes() } ?: return AudioAvailability.Missing
        val valid = entry.optString("text") == card.koreanText &&
            file == "${voice.value}/${card.id.value}.$format" &&
            bytes.size.toLong() == entry.optLong("bytes", -1) &&
            sha256(bytes) == entry.optString("sha256") &&
            hasHeader(bytes, format)
        return if (valid) AudioAvailability.Available(AudioAssetRef(voice, card.id, AssetId(file))) else AudioAvailability.Invalid
    }

    private fun hasHeader(bytes: ByteArray, format: String): Boolean = when (format) {
        "mp3" -> bytes.size > 3 && (bytes.ascii(0, 3) == "ID3" || (bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0))
        "wav" -> bytes.size > 12 && bytes.ascii(0, 4) == "RIFF" && bytes.ascii(8, 4) == "WAVE"
        else -> false
    }

    private fun ByteArray.ascii(from: Int, length: Int) = String(this, from, length, Charsets.US_ASCII)

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private companion object {
        const val MANIFEST = "audio/manifest.json"
        val FORMATS = mapOf(VoiceId.TYPECAST to "mp3", VoiceId.GEMINI to "wav")
    }
}
