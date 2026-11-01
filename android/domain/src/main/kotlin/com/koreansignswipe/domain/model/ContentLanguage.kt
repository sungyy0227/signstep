package com.koreansignswipe.domain.model

/** Maps platform tags to bundled pack IDs. An explicit Chinese script takes precedence over region. */
object ContentLanguage {
    fun packTag(tag: String): String {
        val parts = tag.replace('_', '-').lowercase().split('-')
        val language = parts.first()
        if (language != "zh") return language
        return when {
            "hant" in parts -> "zh-TW"
            "hans" in parts -> "zh-CN"
            parts.any { it in setOf("tw", "hk", "mo") } -> "zh-TW"
            else -> "zh-CN"
        }
    }
}
