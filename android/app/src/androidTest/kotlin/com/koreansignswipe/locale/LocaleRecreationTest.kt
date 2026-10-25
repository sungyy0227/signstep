package com.koreansignswipe.locale

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.LanguageChoice
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** LOC-06~08 on the real APK: the app language changes and recreates the screen; learning, the open answer and filters stay. */
@HiltAndroidTest
class LocaleRecreationTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore
    @Inject lateinit var languages: AppLanguagePort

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
}
