package com.koreansignswipe.domain.model

/** Memory levels of SRS 5.5. Level 0 means never studied and is never stored on a record. */
object MemoryLevel {
    const val NEW = 0
    const val FIRST = 1
    const val LAST_REVIEW = 2
    const val MAX = 5
}

/** What the learner sees for a level: 1–2 Learning, 3–4 Almost there, 5 Mastered. */
enum class MemoryStage {
    LEARNING,
    ALMOST_THERE,
    MASTERED,
    ;

    companion object {
        fun of(level: Int): MemoryStage = when {
            level <= MemoryLevel.LAST_REVIEW -> LEARNING
            level < MemoryLevel.MAX -> ALMOST_THERE
            else -> MASTERED
        }
    }
}
