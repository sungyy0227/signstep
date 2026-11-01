package com.koreansignswipe.locale

import com.koreansignswipe.platform.locale.LanguageChoice
import com.koreansignswipe.platform.locale.LanguageSelectionPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

/** LOC-01~04: which supported language the app shows for an app choice and the device's language list. */
class LanguageSelectionPolicyTest {
    private fun shown(app: List<String>, device: List<String>) = LanguageSelectionPolicy.resolve(app, device)

    @Test fun chineseScriptsAndRegionsSelectTheCorrectPack() {
        for (tag in listOf("zh", "zh-CN", "zh-SG", "zh-Hans", "zh-Hans-SG", "zh_CN")) {
            assertEquals(tag, "zh-CN", shown(listOf(tag), listOf("en")))
        }
        for (tag in listOf("zh-TW", "zh-HK", "zh-MO", "zh-Hant", "zh-Hant-HK", "ZH_hant_TW")) {
            assertEquals(tag, "zh-TW", shown(emptyList(), listOf(tag)))
            assertEquals(LanguageChoice.Explicit("zh-TW"), LanguageSelectionPolicy.choiceOf(listOf(tag)))
        }
        assertEquals("en", shown(emptyList(), listOf("ko-KR")))
    }

    @Test fun systemLocaleListSelectsSupportedLanguage() { // LOC-01, LOC-02
        assertEquals("en", shown(emptyList(), listOf("en-US")))
        assertEquals("en", shown(emptyList(), listOf("en-GB")))
        assertEquals("ja", shown(emptyList(), listOf("ja-JP")))
        assertEquals("the first supported language of the list", "ja", shown(emptyList(), listOf("fr-FR", "ja-JP", "en-US")))
        assertEquals("nothing supported falls back to English", "en", shown(emptyList(), listOf("fr-FR", "de-DE")))
        assertEquals("en", shown(emptyList(), emptyList()))
    }

    @Test fun explicitJapaneseOverridesEnglishDevice() { // LOC-03
        assertEquals("ja", shown(listOf("ja"), listOf("en-US")))
        assertEquals("en", shown(listOf("en"), listOf("ja-JP")))
    }

    @Test fun unsupportedAppChoiceFallsBackToTheDevice() {
        assertEquals("ja", shown(listOf("fr"), listOf("ja-JP")))
    }

    @Test fun systemDefaultClearsTheAppChoice() { // LOC-04
        assertEquals(emptyList<String>(), LanguageSelectionPolicy.appLocalesFor(LanguageChoice.System))
        assertEquals(listOf("ja"), LanguageSelectionPolicy.appLocalesFor(LanguageChoice.Explicit("ja")))
        assertEquals(LanguageChoice.System, LanguageSelectionPolicy.choiceOf(emptyList()))
        assertEquals(LanguageChoice.Explicit("ja"), LanguageSelectionPolicy.choiceOf(listOf("ja-JP")))
        assertEquals("an app tag we do not offer reads as the system default", LanguageChoice.System, LanguageSelectionPolicy.choiceOf(listOf("fr")))
    }
}
