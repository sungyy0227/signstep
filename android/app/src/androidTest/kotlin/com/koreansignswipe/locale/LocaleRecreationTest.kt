package com.koreansignswipe.locale

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.data.storage.RoomPreferencesStore
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PlaybackState
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.KoreanSpeechPort
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForDescription
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.LanguageChoice
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * LOC-05~08 and AUD-13 on the real APK: the app language changes (in the app or from the OS) and recreates the
 * screen; learning, the open answer, the photo viewer, the summary's Undo, filters and the Korean voice stay.
 */
@HiltAndroidTest
class LocaleRecreationTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore
    @Inject lateinit var languages: AppLanguagePort
    @Inject lateinit var speech: KoreanSpeechPort
    @Inject lateinit var database: SignSwipeDatabase

    /** The platform keeps the app language between runs; every test starts and ends on the device language. */
    @Before fun inject() {
        hilt.inject()
        systemDefault()
    }

    @After fun systemDefault() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    private fun saved() = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
    private fun choose(choice: LanguageChoice) = InstrumentationRegistry.getInstrumentation().runOnMainSync { languages.choose(choice) }
    private fun savedVoice() = runBlocking {
        (RoomPreferencesStore(database).observe().first() as PreferencesResult.Loaded).preferences.selectedVoiceId
    }
    private fun chip(name: String) = compose.onNode(hasText(name) and hasClickAction())
    /** The screen follows Room's change notification, a moment after the row itself is written. */
    private fun waitUntilSelected(name: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(name) and hasClickAction() and isSelected()).fetchSemanticsNodes().isNotEmpty()
    }
    private fun viewerOpen() = compose.onAllNodes(hasTestTag("photo-viewer")).fetchSemanticsNodes().isNotEmpty()
    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** The OS recreates the activity on its own schedule; in between there is briefly no Compose tree to query. */
    private fun waitAcrossRecreation(text: String) = compose.waitUntil(10_000) {
        runCatching { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
    }

    /** The OS side of LOC-05: what Settings › Apps › Language does, run as the shell user; no tag clears it. Reads the output to the end. */
    private fun setLocalesFromOs(tag: String?) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.packageName
        val output = instrumentation.uiAutomation.executeShellCommand("cmd locale set-app-locales $app" + tag?.let { " --locales $it" }.orEmpty())
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    @Test fun localeChangeKeepsInFlightCommandAndPending() { // LOC-07
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()
        compose.waitForText("Got it, next sign")
        val before = saved()

        choose(LanguageChoice.Explicit("ja"))
        compose.waitForText("わかった、次へ") // recreated in Japanese, on the same open answer
        compose.onNodeWithText("커피").assertExists()
        assertEquals("the language change writes nothing", before, saved())
        assertEquals(CardId("g01"), saved().state.pendingAnswer)

        choose(LanguageChoice.System)
        compose.waitForText("Got it, next sign")
        compose.onNodeWithText("Got it, next sign").performClick()
        compose.waitForText("2 / 10")
        assertEquals("one confirmation after two recreations", before.revision + 1, saved().revision)
    }

    @Test fun settingsChoiceSurvivesAndRecordsFilterStays() { // LOC-08, FR-24
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("2 / 10")
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.onNodeWithText("My words").performClick()
        compose.waitForTextContaining("Known")
        compose.onNodeWithText("Known 1").performClick()
        val before = saved()

        choose(LanguageChoice.Explicit("ja"))
        compose.waitForText("覚えた 1")
        compose.onNodeWithText("빵집").assertDoesNotExist() // the Known filter is still on: only 커피 is known
        compose.onNodeWithText("커피").assertExists()
        compose.onNodeWithText("設定").performClick()
        compose.waitForText("言語")
        compose.onNodeWithText("English").performScrollTo().performClick()
        compose.waitForText("Language")
        assertEquals(LanguageChoice.Explicit("en"), languages.current().choice)
        assertEquals("no learning write from any language change", before, saved())
    }

    @Test fun photoViewerAndSummaryUndoSurviveTheChange() { // LOC-07: the zoomed photo and the summary's Undo
        compose.passOnboarding()
        compose.startVisibleCategory("Culture & stays")
        compose.waitForText("1 / 3")
        compose.onNodeWithContentDescription("Expand photo").performClick()
        compose.waitUntil(5_000) { viewerOpen() }

        choose(LanguageChoice.Explicit("ja"))
        compose.waitForDescription("写真を閉じる") // recreated in Japanese with the viewer still open
        pressBack()
        compose.waitUntil(5_000) { !viewerOpen() }
        compose.onNodeWithText("1 / 3").assertExists()

        choose(LanguageChoice.System)
        repeat(3) { index ->
            compose.waitForText("${index + 1} / 3")
            compose.onNodeWithContentDescription("I know it").performClick()
        }
        compose.waitForText("Undo last swipe")
        val before = saved()

        choose(LanguageChoice.Explicit("ja"))
        compose.waitForText("最後のスワイプを取り消す")
        assertEquals("the summary writes nothing on recreation", before, saved())
        compose.onNodeWithText("最後のスワイプを取り消す").performClick()
        compose.waitForText("3 / 3")
        assertEquals("Undo still works after the change", 2, saved().state.records.size)
    }

    @Test fun languageChangeKeepsTheVoiceAndTheKoreanClip() { // AUD-13
        compose.passOnboarding()
        compose.onNodeWithText("Settings").performClick()
        compose.waitForText("Korean voice")
        chip("Kore · Gemini").performClick()
        compose.waitUntil(5_000) { savedVoice() == VoiceId.GEMINI }

        choose(LanguageChoice.Explicit("ja"))
        compose.waitForText("韓国語の音声")
        waitUntilSelected("Kore · Gemini")
        assertEquals(VoiceId.GEMINI, savedVoice())
        compose.onNodeWithContentDescription("커피を聞く").performScrollTo().performClick()
        compose.waitUntil(10_000) { speech.state.value is PlaybackState.Playing }
        val playing = speech.state.value as PlaybackState.Playing
        assertEquals("the chosen voice's Korean clip", VoiceId.GEMINI to CardId("g01"), playing.voiceId to playing.cardId)
        compose.waitUntil(15_000) { speech.state.value == PlaybackState.Idle }

        choose(LanguageChoice.System)
        compose.waitForText("Korean voice")
        waitUntilSelected("Kore · Gemini")
        assertEquals(VoiceId.GEMINI, savedVoice())
    }

    @Test fun osLanguageSettingIsFollowed() { // LOC-05: the per-app language set outside the app
        assumeTrue("the OS per-app language setting exists from Android 13", Build.VERSION.SDK_INT >= 33)
        compose.passOnboarding()
        compose.onNodeWithText("Settings").performClick()
        compose.waitForText("Language")
        val before = saved()

        setLocalesFromOs("ja")
        waitAcrossRecreation("言語")
        compose.waitUntil(5_000) { languages.current().choice == LanguageChoice.Explicit("ja") }

        setLocalesFromOs(null)
        waitAcrossRecreation("Language")
        compose.waitUntil(5_000) { languages.current().choice == LanguageChoice.System }
        assertEquals("no learning write from the OS change", before, saved())
    }
}
