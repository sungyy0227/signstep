package com.koreansignswipe.acceptance

import android.os.ParcelFileDescriptor
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.R
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForDescription
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.LanguageChoice
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

/** LOC-16/19, UI-08/09 on the real APK: what TalkBack can read on a question, and 200% text on a narrow, short screen. */
@HiltAndroidTest
class AccessibilityTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val display = LargeTextNarrowScreen()
    @get:Rule(order = 2) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var languages: AppLanguagePort

    @Before fun inject() {
        hilt.inject()
        systemDefault()
    }

    @After fun systemDefault() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    private fun choose(choice: LanguageChoice) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { languages.choose(choice) }

    /** Everything an accessibility service can read: text, descriptions and states of every node, merged or not. */
    private fun spoken(): List<String> = listOf(true, false).flatMap { unmerged ->
        compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = unmerged).fetchSemanticsNodes().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(node.config.getOrNull(SemanticsProperties.StateDescription))
        }
    }

    private fun assertNothingLeaks(answers: List<String>) {
        val readable = spoken()
        val leaked = answers.filter { answer -> readable.any { it.contains(answer, ignoreCase = true) } }
        assertTrue("a question announces its answers: $leaked", leaked.isEmpty())
    }

    /**
     * Reaching a control the way a person does: each scrolling container around it (a chip row inside the page) is
     * first scrolled into its parent's view, then the control into the innermost one; then it is on screen and
     * pressable. A control outside any scrolling container must already be on screen.
     */
    private fun reachable(target: SemanticsMatcher): SemanticsNodeInteraction {
        val containers = hasScrollAction() and hasAnyDescendant(target)
        for (index in 1 until compose.onAllNodes(containers).fetchSemanticsNodes().size) {
            compose.onAllNodes(containers)[index].performScrollTo()
        }
        val node = compose.onNode(target)
        runCatching { node.performScrollTo() }
        return node.assertIsDisplayed().assertHasClickAction()
    }
    private fun reach(text: String) = reachable(hasText(text))
    private fun reachDescribed(text: String) = reachable(hasContentDescription(text))

    @Test fun questionTalkBackDoesNotLeakAnswers() { // LOC-16, UI-09
        // The first card and the two real cards behind it: words, meanings and contexts in both languages.
        val english = listOf("커피", "빵집", "떡볶이", "Coffee", "Bakery", "Spicy rice cakes", "A café sign")
        val japanese = listOf("コーヒー", "パン屋", "トッポッキ", "カフェで見かける看板")
        reach("Start").performClick()
        compose.waitForHome()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        assertNothingLeaks(english + japanese)

        choose(LanguageChoice.Explicit("ja"))
        compose.waitForDescription("わからない — 意味を見る")
        assertNothingLeaks(english + japanese)

        compose.onNodeWithContentDescription("わかる").performClick() // KNOWN opens no answer (FR-26)
        compose.waitForText("2 / 10")
        assertNothingLeaks(listOf("빵집", "떡볶이", "김밥", "Bakery", "パン屋", "トッポッキ", "キンパ"))
    }

    @Test fun largeTextKeepsConfirmationReachable() { // UI-08, LOC-13/19: 200% text, 320dp wide, short height
        reach("Start").performClick()
        compose.waitForHome()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        reachDescribed("Don’t know — show the meaning").performClick()
        compose.waitForText("Got it, next sign")
        reachDescribed("Listen to 커피")
        reach("Got it, next sign").performClick()
        compose.waitForText("2 / 10")
        reachDescribed("I know it")

        choose(LanguageChoice.Explicit("ja"))
        compose.waitForDescription("わからない — 意味を見る")
        reachDescribed("わからない — 意味を見る").performClick()
        compose.waitForText("わかった、次へ")
        reach("わかった、次へ").performClick()
        compose.waitForText("3 / 10")
        reachDescribed("学習を閉じる").performClick()
        compose.waitForHome()
        reach("設定").performClick()
        compose.waitForText("言語")
        reach("English").performClick()
        compose.waitForText("Language")
    }

    /** UI-08, AC-19: the wider phone widths at the same 200% text; 320dp is covered above. */
    @Test fun widerPhoneWidthsKeepTheAnswerReachable() {
        reach("Start").performClick()
        compose.waitForHome()
        compose.startVisibleCategory("Food & cafés")
        listOf(390 to "커피", 430 to "빵집").forEachIndexed { index, (width, korean) ->
            display.widthDp(width)
            compose.waitUntil(10_000) {
                runCatching { compose.activity.resources.configuration.screenWidthDp in width - 1..width + 1 }.getOrDefault(false)
            }
            compose.waitForText("${index + 1} / 10")
            reachDescribed("Don’t know — show the meaning").performClick()
            compose.waitForText("Got it, next sign")
            reachDescribed("Listen to $korean")
            reach("Got it, next sign").performClick()
        }
        compose.waitForText("3 / 10")
        reachDescribed("I know it")
    }

    /**
     * LOC-19 at 200% and 320dp: en-XA (longer accented text) and ar-XB (right to left) reach the same answer
     * controls. Pseudo locales are not app languages, so the content stays English while every UI string changes.
     */
    @Test fun pseudoLocalesKeepTheAnswerReachable() {
        fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
        fun closeCenterX() = compose.onNodeWithContentDescription(string(R.string.close_learning)).fetchSemanticsNode().boundsInRoot.center.x
        fun pseudo(tag: String) = InstrumentationRegistry.getInstrumentation().runOnMainSync {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }

        pseudo("en-XA")
        compose.waitUntil(10_000) { runCatching { string(R.string.intro_start) != "Start" }.getOrDefault(false) }
        compose.waitForText(string(R.string.intro_start))
        reach(string(R.string.intro_start)).performClick()
        compose.waitForHome()
        val food = "Food & cafés"
        compose.waitForDescription(string(R.string.show_category, food))
        reachDescribed(string(R.string.show_category, food)).performClick()
        reachDescribed(string(R.string.start_category, food)).performClick()
        compose.waitForText(string(R.string.sign_count, 1, 10))
        reachDescribed(string(R.string.classify_review_description)).performClick()
        compose.waitForText(string(R.string.answer_next))
        reach(string(R.string.answer_next)).performClick()
        compose.waitForText(string(R.string.sign_count, 2, 10))
        assertTrue("Close starts on the left in LTR", closeCenterX() < compose.onRoot().fetchSemanticsNode().size.width / 2f)

        pseudo("ar-XB")
        compose.waitUntil(10_000) {
            runCatching { compose.activity.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL }.getOrDefault(false)
        }
        compose.waitForDescription(string(R.string.close_learning))
        assertTrue("Close moves to the start edge, the right in RTL", closeCenterX() > compose.onRoot().fetchSemanticsNode().size.width / 2f)
        reachDescribed(string(R.string.classify_review_description)).performClick()
        compose.waitForText(string(R.string.answer_next))
        reach(string(R.string.answer_next)).performClick()
        compose.waitForText(string(R.string.sign_count, 3, 10))
    }
}

/**
 * 200% font and a 320dp-wide, short window (the density of the real panel is raised), set before the activity
 * starts and undone after the test; [widthDp] changes the width during a test. Shell settings are what the user
 * changes in Display settings.
 */
class LargeTextNarrowScreen : ExternalResource() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use {
            String(it.readBytes())
        }

    private var panelWidth = 0

    override fun before() {
        val size = Regex("""(\d+)x(\d+)""").findAll(shell("wm size")).last().destructured
        panelWidth = minOf(size.component1().toInt(), size.component2().toInt())
        widthDp(320)
        shell("settings put system font_scale 2.0")
    }

    /** Raises or lowers the density so the panel is [dp] wide; the activity is recreated for the new size. */
    fun widthDp(dp: Int) {
        shell("wm density ${panelWidth * 160 / dp}")
    }

    override fun after() {
        shell("settings put system font_scale 1.0")
        shell("wm density reset")
        // The launcher and system UI redraw for the old density; the next test's activity launch waits on them otherwise.
        Thread.sleep(3_000)
    }
}
