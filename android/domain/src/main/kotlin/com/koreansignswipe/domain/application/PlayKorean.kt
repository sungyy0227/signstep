package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.StopReason
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.IdGenerator
import com.koreansignswipe.domain.port.KoreanSpeechPort

/**
 * Listen: plays the selected voice's own clip of the card's Korean text from the start, as a new request.
 * A missing or damaged clip is reported, never replaced by the other voice (AUD-07). Nothing ever plays
 * by itself; only this is called, from a Listen tap.
 */
class PlayKorean(private val catalog: CatalogPort, private val speech: KoreanSpeechPort, private val ids: IdGenerator) {
    enum class Result { STARTED, UNAVAILABLE }

    suspend operator fun invoke(voice: VoiceId, cardId: CardId): Result =
        when (val clip = catalog.availableAudio(voice, cardId)) {
            is AudioAvailability.Available -> {
                speech.play(clip.asset, ids.next())
                Result.STARTED
            }
            AudioAvailability.Missing, AudioAvailability.Invalid -> Result.UNAVAILABLE
        }
}

/** Stop, Cancel and every screen change that must silence the clip. */
class StopKorean(private val speech: KoreanSpeechPort) {
    suspend operator fun invoke(reason: StopReason) = speech.stop(reason)
}
