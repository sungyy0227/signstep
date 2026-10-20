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

/** Korean voice choice, independent of the learner's language. */
@JvmInline value class VoiceId(val value: String) {
    override fun toString(): String = value

    companion object {
        val TYPECAST = VoiceId("typecast")
        val GEMINI = VoiceId("gemini")
        val SUPPORTED = listOf(TYPECAST, GEMINI)
        val DEFAULT = TYPECAST

        /** Unknown or unreadable stored ids start with the default voice (AUD-01). */
        fun orDefault(raw: String?): VoiceId = SUPPORTED.firstOrNull { it.value == raw } ?: DEFAULT
    }
}

/** BCP 47 language tag. Supported packs are looked up, not fixed in an enum. */
@JvmInline value class LearnerLocale(val tag: String) {
    /** Primary language subtag, e.g. `ja` for `ja-JP`. */
    val language: String get() = tag.substringBefore('-').substringBefore('_').lowercase()
    override fun toString(): String = tag
}
