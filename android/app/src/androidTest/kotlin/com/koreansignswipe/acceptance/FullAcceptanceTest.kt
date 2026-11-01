package com.koreansignswipe.acceptance

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForDescription
import com.koreansignswipe.flow.waitForHome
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * AC/FR end to end on the real APK and an empty Room database (P18): the HTML prototype's journey in English,
 * then the same learning continued in Japanese, with only the buttons a learner sees.
 */
@HiltAndroidTest
class FullAcceptanceTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore
    @Inject lateinit var languages: AppLanguagePort

    @Before fun inject() {
        hilt.inject()
        systemDefault()
    }

    @After fun systemDefault() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    private fun saved() = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
    private fun choose(choice: LanguageChoice) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { languages.choose(choice) }

    private fun answerAndContinue(dontKnow: String, next: String) {
        compose.onNodeWithContentDescription(dontKnow).performClick()
        compose.waitForText(next)
        compose.onNodeWithText(next).performClick()
    }

    @Test fun fullPrototypeJourneyInEnglishAndJapanese() { // AC-01~12, FR-24, LOC-01/03/17
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        for (index in 1..10) {
            compose.waitForText("$index / 10")
            if (index % 2 == 1) {
                compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()
                if (index == 1) compose.waitForText("Coffee") // the English meaning, only after the choice
                val next = if (index == 10) "See my results" else "Got it, next sign"
                compose.waitForText(next)
                compose.onNodeWithText(next).performClick()
            } else {
                compose.onNodeWithContentDescription("I know it").performClick()
            }
        }
        compose.waitForTextContaining("Session complete")
        compose.onNodeWithText("Back to home").performClick()
        compose.waitForHome()
        compose.waitForText("Review 5")

        choose(LanguageChoice.Explicit("ja"))
        compose.waitForText("復習 5") // the same learning, now in Japanese
        compose.waitForDescription("旅行・施設を表示")
        compose.onNodeWithContentDescription("旅行・施設を表示").performScrollTo().performClick()
        compose.waitForDescription("旅行・施設を始める")
        compose.onNodeWithContentDescription("旅行・施設を始める").performScrollTo().performClick()
        for (index in 1..10) {
            compose.waitForText("$index / 10")
            if (index % 2 == 1) {
                compose.onNodeWithContentDescription("わからない — 意味を見る").performClick()
                if (index == 1) compose.waitForText("ゲストハウス") // the Japanese bundled meaning
                compose.waitForText("わかった、次へ")
                compose.onNodeWithText("わかった、次へ").performClick()
            } else {
                compose.onNodeWithContentDescription("わかる").performClick()
            }
        }
        compose.waitForTextContaining("セッション完了")
        compose.onNodeWithText("ホームに戻る").performClick()
        compose.waitForHome()
        compose.onNodeWithText("単語帳").performClick()
        compose.waitForText("버스정류장")

        choose(LanguageChoice.System)
        compose.waitForText("My words")
        val state = saved().state
        assertEquals(20, state.records.size)
        assertEquals(10, state.records.values.count { it.status == LearningStatus.REVIEW })
        assertEquals(SessionLifecycle.COMPLETED, state.session?.lifecycle)
        assertNull(state.pendingAnswer)
        assertEquals("the language lives in the platform only", LanguageChoice.System, languages.current().choice)
    }
}
