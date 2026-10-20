package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.VoiceId

/** Bundled, offline content. Cards are language independent; text comes from per-language packs. */
interface CatalogPort {
    suspend fun readCards(): CatalogResult
    suspend fun readExplanation(cardId: CardId, locale: LearnerLocale): ExplanationResult
    /** Category and location display text; added to the design-spec outline for SC-02/SC-04. */
    suspend fun readLabels(locale: LearnerLocale): LabelsResult
    suspend fun availableAudio(voiceId: VoiceId, cardId: CardId): AudioAvailability
}
