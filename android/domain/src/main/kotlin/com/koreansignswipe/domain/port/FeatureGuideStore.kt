package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.FeatureGuide

/** Tutorial acknowledgements are separate from learning, language, scans and saved signs. */
interface FeatureGuideStore {
    suspend fun hasSeen(guide: FeatureGuide): Boolean
    suspend fun markSeen(guide: FeatureGuide): Boolean
}
