package com.koreansignswipe.acceptance

import android.content.res.Configuration
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.R
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.port.KoreanSpeechPort
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.waitForDescription
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.LanguageChoice
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.util.Locale
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI-11, LOC-17: with the network off, the installed APK alone switches to Japanese and serves photos, meanings and clips. */
@HiltAndroidTest
class OfflineLanguageTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var languages: AppLanguagePort
    @Inject lateinit var speech: KoreanSpeechPort
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }

    /** What the quick settings toggles do; airplane mode has a shell command from Android 11. */
    private fun network(on: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) shell("cmd connectivity airplane-mode ${if (on) "disable" else "enable"}")
        shell("svc wifi ${if (on) "enable" else "disable"}")
        shell("svc data ${if (on) "enable" else "disable"}")
    }

    /** Read from the system: the app does not hold ACCESS_NETWORK_STATE (UI-14). */
    private fun online() = !String(shell("dumpsys connectivity")).contains("Active default network: none")

    @Before fun offline() {
        hilt.inject()
        instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }
        network(on = false)
        // Before Android 11 the shell user cannot switch the radios; the host cuts the network (adb root, svc) instead.
        val offline = runCatching { compose.waitUntil(15_000) { !online() } }.isSuccess
        assumeTrue("the network is still on: switch it off from the host before this test", offline)
    }

    @After fun restore() {
        instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }
        network(on = true)
    }

    @Test fun offlineInstallNeedsNoLanguageDownload() {
        val info = context.applicationInfo
        assertTrue("one installed APK, no language split to fetch: ${info.splitSourceDirs?.toList()}", info.splitSourceDirs.isNullOrEmpty())
        val japanese = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.JAPANESE) })
        assertEquals("わかった、次へ", japanese.getString(R.string.answer_next))
        assertEquals(listOf("en.json", "ja.json", "zh-CN.json", "zh-TW.json"), context.assets.list("explanations")?.sorted())
        val clips = listOf("korean").sumOf { voice -> context.assets.list("audio/$voice").orEmpty().count { !it.endsWith(".json") } }
        assertEquals("30 Korean clips in the APK", 30, clips)
        assertEquals("30 photos in the APK", 30, context.assets.list("scenes").orEmpty().size)

        compose.passOnboarding()
        instrumentation.runOnMainSync { languages.choose(LanguageChoice.Explicit("ja")) }
        compose.waitForDescription("食べ物・カフェを表示")
        compose.onNodeWithContentDescription("食べ物・カフェを表示").performScrollTo().performClick()
        compose.waitForDescription("食べ物・カフェを始める")
        compose.onNodeWithContentDescription("食べ物・カフェを始める").performScrollTo().performClick()
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("わからない — 意味を見る").performClick()
        compose.waitForText("コーヒー")
        compose.onNodeWithText("看板では、コーヒーを提供するカフェを示すことが多い言葉です。他の飲み物はメニューで確認しましょう。").assertExists()
        compose.onNodeWithContentDescription("커피を聞く").performScrollTo().performClick()
        compose.waitUntil(10_000) { speech.state.value is PlaybackState.Playing }
        assertEquals(CardId("g01"), (speech.state.value as PlaybackState.Playing).cardId)
        assertTrue("still offline", !online())
    }
}
