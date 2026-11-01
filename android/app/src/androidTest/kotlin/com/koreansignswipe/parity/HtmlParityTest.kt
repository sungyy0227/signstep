package com.koreansignswipe.parity

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.QuizBankResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.QuizBankPort
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForDescription
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Phase 15: every action of the prototype (`src/app.js`, its `data-action` handlers and the swipe
 * callbacks) reached on the real APK and Room, and the screens whose layout the prototype fixes. The
 * JVM HtmlParityChecklistTest keeps [PROTOTYPE_ACTIONS] equal to the prototype's handlers and maps the
 * fault-only ones to the failure tests that drive them.
 */
@HiltAndroidTest
class HtmlParityTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore
    @Inject lateinit var catalog: CatalogPort
    @Inject lateinit var quizBank: QuizBankPort

    @Before fun inject() = hilt.inject()

    private val done = linkedSetOf<String>()

    /** Runs one prototype action and remembers that it had a working route. */
    private fun act(action: String, step: () -> Unit) {
        step()
        done += action
    }

    private fun state(): LearningState = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning.state }
    private fun click(text: String) = compose.onNodeWithText(text).also { reveal(it) }.performClick()
    private fun clickDescribed(description: String) = compose.onNodeWithContentDescription(description).also { reveal(it) }.performClick()

    /** Scrolls a control into view where it sits in a scrolling column; fixed bars need nothing. */
    private fun reveal(node: SemanticsNodeInteraction) {
        runCatching { node.performScrollTo() }
    }
    private fun shown(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    private fun bounds(text: String): Rect = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private fun deckShown() = compose.waitUntil(10_000) { shown(hasTestTag("deck-front")) }

    private fun drag(fraction: Float, release: Boolean = true) = compose.onNodeWithTag("deck-front").performTouchInput {
        down(center)
        moveBy(Offset(width * fraction / 2, 0f))
        moveBy(Offset(width * fraction / 2, 0f))
        if (release) up()
    }

    /** A study day last month, so the calendar's Previous month has somewhere to go. */
    private fun seedLastMonth() = runBlocking {
        val lastMonth = LocalDateKey.of(LocalDate.now().minusMonths(1).withDayOfMonth(1))
        learning.commit(LearningChange("parity-seed", 0L, LearningCommand.ResetLearning, System.currentTimeMillis(),
            LearningState.EMPTY.copy(studyDays = mapOf(lastMonth to 2))))
    }

    @Test fun allPrototypeActionsHaveWorkingRoutes() {
        seedLastMonth()
        act("onboarding-done") { compose.passOnboarding() }
        act("home-cat") {
            clickDescribed("Show Travel & facilities")
            compose.waitForDescription("Start Travel & facilities")
            clickDescribed("Show Food & cafés")
        }
        act("category") { clickDescribed("Start Food & cafés"); compose.waitForText("1 / 10"); deckShown() }

        act("photo") { clickDescribed("Expand photo"); compose.waitForText("Photo") }
        act("zoom-in") { clickDescribed("Zoom in"); compose.waitForText("150%") }
        act("zoom-out") { clickDescribed("Zoom out"); compose.waitForText("100%") }
        act("zoom-reset") { clickDescribed("Zoom in"); clickDescribed("Reset view"); compose.waitForText("100%") }
        act("back") { clickDescribed("Close photo"); deckShown() }
        act("photo-tap") { compose.onNodeWithTag("deck-front").performClick(); compose.waitForText("Photo"); clickDescribed("Close photo"); deckShown() }

        act("mark-review") { clickDescribed("Don’t know — show the meaning"); compose.waitForText("Got it, next sign") }
        act("audio") {
            clickDescribed("Listen to 커피")
            compose.waitForDescription("Stop Korean audio")
            // The clip is short; Stop is pressed only while it is still loading or playing.
            if (shown(hasContentDescription("Stop Korean audio"))) runCatching { clickDescribed("Stop Korean audio") }
            compose.waitForDescription("Listen to 커피")
        }
        act("answer-continue") { click("Got it, next sign"); compose.waitForText("2 / 10") }

        // My words before anything is known: the Known filter is empty and offers Show all (EM-04).
        act("back") { clickDescribed("Close learning"); compose.waitForHome() }
        act("records") { click("My words"); compose.waitForTextContaining("To review") }
        act("record-filter") { click("Known 0"); compose.waitForText("Nothing in this filter.") }
        act("show-all") { click("Show all"); compose.waitForText("All 1") }
        act("home") { click("Learn"); compose.waitForHome() }
        act("continue") { click("Continue learning"); compose.waitForText("2 / 10"); deckShown() }

        act("mark-known") { clickDescribed("I know it"); compose.waitForText("I didn’t know") }
        // The correction is a Don't know: its answer opens, and Undo there brings the card back.
        act("not-known") { click("I didn’t know"); compose.waitForText("Got it, next sign") }
        act("undo") { click("Undo this swipe"); compose.waitForText("2 / 10"); deckShown() }
        act("hold-peek") {
            drag(0.5f, release = false)
            compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("peek"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("deck-front").performTouchInput { moveBy(Offset(-width * 0.5f, 0f)); up() }
            compose.waitForText("2 / 10")
        }
        act("swipe-known") { drag(0.6f); compose.waitForText("3 / 10"); deckShown() }
        act("swipe-review") { drag(-0.6f); compose.waitForText("Got it, next sign"); click("Got it, next sign"); compose.waitForText("4 / 10") }
        act("back") { clickDescribed("Close learning"); compose.waitForHome() }

        // All signs: a known-ones-included set, the replace dialog, and the session summary.
        act("browse") { clickDescribed("All signs"); compose.waitForText("Set 1") }
        act("browse-filter") { click("Travel & facilities"); compose.waitForText("10 signs · known ones included") }
        assertBrowseFollowsThePrototype()
        act("set") { click("Start this set"); compose.waitForText("You have a session in progress.") }
        act("modal") {
            click("Cancel")
            compose.waitForText("Set 1")
            click("Start this set")
            compose.waitForText("Start new session")
            click("Start new session")
            compose.waitForText("1 / 10")
        }
        deckShown()
        clickDescribed("Don’t know — show the meaning")
        compose.waitForText("Got it, next sign")
        click("Got it, next sign")
        compose.waitForText("2 / 10"); deckShown()
        clickDescribed("I know it")
        compose.waitForText("3 / 10"); deckShown()
        clickDescribed("I know it")
        for (position in 4..10) {
            compose.waitForText("$position / 10"); deckShown()
            clickDescribed("I know it")
        }
        compose.waitForTextContaining("Session complete")
        assertSummaryFollowsThePrototype(review = 1)
        act("session-review") { click("Review 1 again"); compose.waitForText("1 / 1"); deckShown() }
        clickDescribed("I know it")
        compose.waitForTextContaining("Session complete")
        act("undo") { click("Undo last swipe"); compose.waitForText("1 / 1"); deckShown() }
        clickDescribed("I know it")
        compose.waitForTextContaining("Session complete")
        act("home") { click("Back to home"); compose.waitForHome() }

        // Travel & facilities is now all known: nothing ready, so home offers to browse it (EM-01).
        clickDescribed("Show Travel & facilities")
        clickDescribed("Start Travel & facilities")
        compose.waitForText("No signs are ready in Travel & facilities. You can still browse all signs.")
        act("browse-category") { click("Browse this category"); compose.waitForText("10 signs · known ones included") }
        clickDescribed("Go back")
        compose.waitForHome()

        act("streak") { compose.onNode(hasContentDescription("Open your study calendar", substring = true)).performScrollTo().performClick(); compose.waitForText("Study streak") }
        val thisMonth = LocalDate.now()
        act("month-prev") { clickDescribed("Previous month"); compose.waitForText(monthTitle(thisMonth.minusMonths(1))) }
        act("month-next") { clickDescribed("Next month"); compose.waitForText(monthTitle(thisMonth)) }
        clickDescribed("Go back")
        compose.waitForHome()

        // Settings before the quiz, so Check first is in force there.
        act("settings") { click("Settings"); compose.waitForText("Korean playback speed") }
        act("voice") { click("Slow · 0.8×"); compose.waitForText("Slow · 0.8×") }
        act("grading") { click("Check first"); compose.waitForText("Tap a choice, then press Check answer. You can change your choice before checking.") }
        act("tutorial") { click("How swiping works"); compose.waitForText("Done"); click("Done"); compose.waitForText("Korean playback speed") }
        act("home") { click("Learn"); compose.waitForHome() }

        val toReview = state().records.count { it.value.isReview }
        act("review") { clickDescribed("Review $toReview signs"); compose.waitForText("1 / $toReview") }
        clickDescribed("Close learning")
        compose.waitForHome()

        playQuizWithOneWrongAnswer()

        act("records") { click("My words"); compose.waitForTextContaining("To review") }
        assertRecordCardsFollowThePrototype()
        act("detail") { click("빵집"); compose.waitForText("Memory level") }
        act("photo") { clickDescribed("Expand photo"); compose.waitForText("Photo"); clickDescribed("Close photo"); compose.waitForText("Memory level") }
        act("back") { clickDescribed("Go back"); compose.waitForTextContaining("To review") }

        act("settings") { click("Settings"); compose.waitForText("Korean playback speed") }
        act("reset") {
            click("Reset learning progress")
            compose.waitForText("Reset learning progress?")
            click("Cancel")
            click("Reset learning progress")
            compose.onNodeWithTag("confirm-reset").performClick()
            compose.waitForText("Learning progress reset.")
        }
        assertTrue("reset leaves no learning", state().records.isEmpty())

        assertEquals("every prototype action on the normal path was reached", JOURNEY_ACTIONS, done.toSet())
    }

    /** SC-11..13 with Check first: one deliberate wrong pick, the leave dialog, results, review wrong words and play again. */
    private fun playQuizWithOneWrongAnswer() {
        val bank = runBlocking { (quizBank.readBank(LearnerLocale("en")) as QuizBankResult.Loaded).bank }
        val cards = runBlocking { (catalog.readCards() as CatalogResult.Loaded).catalog.cards }
        fun answerOf(prompt: String) = cards.first { card -> card.id == bank.items.first { it.prompt == prompt }.cardId }.koreanText
        fun prompt() = bank.items.map { it.prompt }.first { shown(hasText(it)) }
        fun optionText(index: Int) = compose.onNodeWithTag("quiz-option-$index").fetchSemanticsNode().let { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.substringBefore(", option")
                ?: textOf(node)
        }
        fun pick(wrong: Boolean) {
            val answer = answerOf(prompt())
            val index = (0..3).first { (optionText(it) == answer) != wrong }
            compose.onNodeWithTag("quiz-option-$index").performClick()
            click("Check answer")
            compose.waitUntil(10_000) { shown(hasText("Correct") or hasText("Not quite")) }
        }

        act("quiz") { clickDescribed("Quiz"); compose.waitForText("Read the English clue and pick the Korean word that fits.") }
        act("quiz-mode") { click("Category"); compose.waitForText("Words from one deck") }
        act("quiz-cat") { click("Travel & facilities 10"); compose.waitForText("Start quiz") }
        act("quiz-start") { click("Start quiz"); compose.waitForText("1 / 10") }
        act("quiz-option") { pick(wrong = true) }
        done += "quiz-check"
        act("quiz-next") { click("Next question"); compose.waitForText("2 / 10") }
        act("back") { clickDescribed("Leave quiz"); compose.waitForText("Leave this quiz?"); click("Keep going"); compose.waitForText("2 / 10") }
        pick(wrong = false)
        click("Next question")
        for (position in 3..10) {
            compose.waitForText("$position / 10")
            pick(wrong = false)
            click(if (position == 10) "See results" else "Next question")
        }
        compose.waitForText("Quiz complete")
        compose.onNodeWithText("9 of 10 correct").assertExists()
        act("quiz-again") { click("Play again"); compose.waitForText("Start quiz") }
        click("Start quiz")
        compose.waitForText("1 / 10")
        repeat(10) { index ->
            pick(wrong = index == 0)
            click(if (index == 9) "See results" else "Next question")
        }
        compose.waitForText("Quiz complete")
        act("quiz-review-wrong") {
            click("Review wrong words")
            compose.waitForText("You have a session in progress.") // the home Review session is still open
            click("Start new session")
            compose.waitForText("1 / 1")
        }
        clickDescribed("Close learning")
        compose.waitForHome()
    }

    /** SC-05 as in the prototype: no title, two stat cards, then Review N again beside Back to home. */
    private fun assertSummaryFollowsThePrototype(review: Int) {
        compose.onNodeWithContentDescription("Close results").assertExists()
        assertTrue("the summary has no category title", compose.onAllNodesWithText("Travel & facilities").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Review tomorrow").assertExists()
        val again = bounds("Review $review again")
        val home = bounds("Back to home")
        assertEquals("Review again and Back to home share one row", again.center.y, home.center.y, 2f)
        assertTrue("Review again comes first", again.right <= home.left)
    }

    /** SC-03 as in the prototype: the chips wrap inside the screen and each set lists its words in two columns. */
    private fun assertBrowseFollowsThePrototype() {
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        listOf("Food & cafés", "Shops & daily life", "Travel & facilities").forEach { chip ->
            val node = compose.onNodeWithText(chip, useUnmergedTree = true).fetchSemanticsNode()
            val box = node.boundsInRoot
            assertTrue("$chip is fully on screen, not clipped by a scrolling row", box.left >= 0f && box.right <= width && box.width >= node.size.width - 1)
        }
        click("Food & cafés")
        compose.waitForText("10 signs · known ones included")
        val columns = listOf("커피", "빵집", "떡볶이", "김밥").map { bounds(it).left }.distinct()
        assertEquals("two columns of words", 2, columns.size)
        click("Travel & facilities")
        compose.waitForText("10 signs · known ones included")
    }

    /** SC-06 as in the prototype: the stage tag sits at the top right of each word card, level with the Korean word. */
    private fun assertRecordCardsFollowThePrototype() {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("빵집"))
        val word = bounds("빵집")
        val stage = compose.onAllNodesWithText("Almost there", useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.minBy { kotlin.math.abs(it.center.y - word.center.y) }
        assertTrue("the stage tag is to the right of the word", stage.left > word.right)
        assertTrue("the stage tag is level with the word", stage.top < word.bottom && stage.bottom > word.top)
    }

    @Test fun questionSemanticsNeverContainMeaning() { // NFR-05, LOC-16 baseline in English
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        val session = state().session!!
        val words = runBlocking {
            val cards = (catalog.readCards() as CatalogResult.Loaded).catalog.cards.associateBy { it.id }
            session.cardIds.associateWith { id ->
                val explanation = (catalog.readExplanation(id, LearnerLocale("en")) as ExplanationResult.Found).explanation
                listOf(cards.getValue(id).koreanText, explanation.meaning, explanation.context)
            }
        }
        session.cardIds.forEachIndexed { index, id ->
            compose.waitForText("${index + 1} / ${session.cardIds.size}")
            deckShown()
            val visible = session.cardIds.drop(index).take(3) // the question and the two cards drawn behind it
            val spoken = everyTextAndDescription()
            visible.forEach { shownId ->
                words.getValue(shownId).forEach { secret ->
                    assertFalse("question ${index + 1} exposes '$secret' of ${shownId.value}", spoken.any { it.contains(secret) })
                }
            }
            if (index < session.cardIds.lastIndex) drag(0.6f) else assertEquals(id, session.cardIds.last())
        }
    }

    /** The prototype's photo is a modal dialog: nothing under it can be reached, by touch or by TalkBack (NFR-04). */
    @Test fun photoViewerHidesTheScreenUnderneath() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        deckShown()
        clickDescribed("Expand photo")
        compose.waitUntil(10_000) { shown(hasTestTag("photo-viewer")) }
        listOf("I know it", "Don’t know — show the meaning", "Close learning", "Expand photo").forEach { hidden ->
            assertFalse("TalkBack can reach '$hidden' under the photo", shown(hasContentDescription(hidden)))
        }
        assertFalse(shown(hasText("Undo")))
        clickDescribed("Close photo")
        deckShown()
        compose.onNodeWithContentDescription("I know it").assertExists()

        clickDescribed("I know it")
        compose.waitForText("2 / 10")
        clickDescribed("Close learning")
        compose.waitForHome()
        click("My words")
        click("커피")
        compose.waitForText("Memory level")
        clickDescribed("Expand photo")
        compose.waitUntil(10_000) { shown(hasTestTag("photo-viewer")) }
        assertFalse("TalkBack can reach the detail under the photo", shown(hasText("Memory level")) || shown(hasContentDescription("Go back")))
    }

    /** NFR-04: every control on the main screens can be touched over at least 48dp × 48dp. */
    @Test fun controlsHaveFortyEightDpTouchTargets() {
        val small = mutableListOf<String>()
        fun check(screen: String) {
            val minPx = with(compose.density) { 48.dp.toPx() } - 1f
            compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { node ->
                val touch = node.touchBoundsInRoot
                if (node.boundsInRoot.isEmpty) return@forEach // scrolled out of view; checked where it is shown
                if (touch.width < minPx || touch.height < minPx) {
                    val name = node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: textOf(node) ?: "?"
                    small += "$screen: $name ${with(compose.density) { "${touch.width.toDp()}×${touch.height.toDp()}" }}"
                }
            }
        }
        compose.passOnboarding()
        check("home")
        clickDescribed("Start Food & cafés")
        compose.waitForText("1 / 10")
        deckShown()
        check("learning")
        clickDescribed("Don’t know — show the meaning")
        compose.waitForText("Got it, next sign")
        check("answer")
        click("Got it, next sign")
        clickDescribed("Close learning")
        compose.waitForHome()
        click("Settings")
        compose.waitForText("Korean playback speed")
        check("settings")
        click("My words")
        compose.waitForTextContaining("To review")
        check("records")
        assertEquals("controls under 48dp", emptyList<String>(), small)
    }

    /** Text and descriptions of every node, merged and unmerged: what TalkBack and the screen can say. */
    private fun everyTextAndDescription(): List<String> = listOf(true, false).flatMap { unmerged ->
        compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = unmerged).fetchSemanticsNodes().flatMap { node ->
            listOfNotNull(textOf(node)) + node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(node.config.getOrNull(SemanticsProperties.StateDescription))
        }
    }

    private fun monthTitle(date: LocalDate) = date.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))

    private fun textOf(node: SemanticsNode): String? = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }

    companion object {
        /**
         * The prototype's handlers (`actions` in src/app.js, the dialog buttons as `modal`) plus its swipe and
         * photo callbacks, minus `meaning`, which no button of the current prototype carries.
         */
        val PROTOTYPE_ACTIONS = setOf(
            "home", "records", "settings", "browse", "back", "onboarding-done", "tutorial", "category", "review",
            "session-review", "continue", "browse-category", "home-cat", "streak", "month-prev", "month-next",
            "browse-filter", "set", "photo", "audio", "voice", "mark-review", "mark-known", "not-known", "undo",
            "answer-continue", "quiz", "quiz-mode", "quiz-cat", "quiz-start", "quiz-option", "quiz-check", "quiz-next",
            "quiz-again", "quiz-review-wrong", "grading", "record-filter", "show-all", "detail", "reset", "read-retry",
            "retry", "cancel-error", "image-retry", "skip", "modal", "zoom-in", "zoom-out", "zoom-reset",
            "swipe-known", "swipe-review", "hold-peek", "photo-tap",
        )

        /** Reached only after a read, save or photo failure; the checklist names the test that injects each one. */
        val FAULT_ACTIONS = setOf("read-retry", "retry", "cancel-error", "image-retry", "skip")

        val JOURNEY_ACTIONS = PROTOTYPE_ACTIONS - FAULT_ACTIONS
    }
}
