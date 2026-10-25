package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.QuizBankResult

/** The bundled four-choice clues for the learner's language (English now; Japanese in Phase 17). */
interface QuizBankPort {
    suspend fun readBank(locale: LearnerLocale): QuizBankResult
}
