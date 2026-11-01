package com.koreansignswipe.domain.model

/** Locale-independent catalog key such as `g01`. Ordering is the stable tie-breaker in selection. */
@JvmInline value class CardId(val value: String) : Comparable<CardId> {
    override fun compareTo(other: CardId): Int = value.compareTo(other.value)
    override fun toString(): String = value
}

@JvmInline value class CategoryId(val value: String) {
    override fun toString(): String = value
}

@JvmInline value class SessionId(val value: String) {
    override fun toString(): String = value
}

/** Logical asset key. Uris, file handles and encoded bytes stay outside the core. */
@JvmInline value class AssetId(val value: String) {
    override fun toString(): String = value
}

/** Reference area of a fictional scene; its display text lives in each language pack. */
@JvmInline value class LocationId(val value: String) {
    override fun toString(): String = value
}

/** Playback choice for the single Korean recording, independent of the learner's language.
 * Legacy stored keys remain stable: typecast = normal, gemini = slow. No Room migration is needed.
 */
@JvmInline value class VoiceId(val value: String) {
    override fun toString(): String = value
    val playbackMode: KoreanPlaybackMode get() = if (this == SLOW) KoreanPlaybackMode.SLOW else KoreanPlaybackMode.NORMAL

    companion object {
        val TYPECAST = VoiceId("typecast")
        val GEMINI = VoiceId("gemini")
        val NORMAL = TYPECAST
        val SLOW = GEMINI
        val SUPPORTED = listOf(NORMAL, SLOW)
        val DEFAULT = NORMAL

        /** Unknown or unreadable stored ids start with the default voice (AUD-01). */
        fun orDefault(raw: String?): VoiceId = SUPPORTED.firstOrNull { it.value == raw } ?: DEFAULT
    }
}

/** Speed changes preserve pitch; both modes play exactly the same local WAV. */
enum class KoreanPlaybackMode(val speed: Float, val pitch: Float = 1f) {
    NORMAL(1f), SLOW(0.8f),
}

/** BCP 47 language tag. Supported packs are looked up, not fixed in an enum. */
@JvmInline value class LearnerLocale(val tag: String) {
    /** Bundled pack tag, preserving the Chinese script distinction. */
    val language: String get() = ContentLanguage.packTag(tag)
    override fun toString(): String = tag
}
