package com.koreansignswipe.learning

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.flow.containsAnywhere
import com.koreansignswipe.ui.learning.Answer
import com.koreansignswipe.ui.learning.DeckCard
import com.koreansignswipe.ui.learning.LearningActions
import com.koreansignswipe.ui.learning.LearningContent
import com.koreansignswipe.ui.learning.LearningUiState
import com.koreansignswipe.ui.learning.SessionHeader
import com.koreansignswipe.ui.learning.SpeechSlot
import com.koreansignswipe.ui.theme.SignSwipeTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** SC-04 and DG-01 of the confirmed design (index.html, 2026-10-24) as rendered from a state. */
class LearningScreenDesignTest {
    @get:Rule val compose = createComposeRule()

    private val header = SessionHeader("Food & cafés", index = 1, total = 10, done = 0)
    private val card = DeckCard(CardId("g01"), AssetId("g01"), "Ikseon-dong · Seoul", isNew = true)
    private val answer = Answer("커피", "Coffee", "A café sign. Step inside for a coffee.")

    private fun exists(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun anywhere(text: String) = compose.onAllNodes(containsAnywhere(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    /** What TalkBack reads: the merged tree, where `clearAndSetSemantics` removes the children. */
    private fun accessible(text: String) = compose.onAllNodes(containsAnywhere(text)).fetchSemanticsNodes().isNotEmpty()

    @Test fun questionShowsChipsAndTheHoldHint() {
        compose.setContent { SignSwipeTheme { LearningContent(LearningUiState.Question(header, listOf(card)), LearningActions()) } }
        compose.onNodeWithText("1 / 10").assertIsDisplayed()
        compose.onNodeWithText("New word").assertIsDisplayed()
        compose.onNodeWithText("Ikseon-dong · Seoul").assertIsDisplayed()
        compose.onNodeWithText("Not sure? Swipe right and hold to check").assertIsDisplayed()
        assertFalse(exists("peek"))
        assertFalse(anywhere("Coffee"))
    }

    @Test fun heldPreviewIsShownButNotInTheAccessibilityTree() { // FR-26 6.3
        compose.setContent { SignSwipeTheme { LearningContent(LearningUiState.Question(header, listOf(card), peek = answer), LearningActions()) } }
        assertTrue(exists("peek"))
        assertTrue("the preview is drawn", anywhere("Coffee"))
        assertFalse("TalkBack never reads the preview", accessible("Coffee"))
        assertFalse(accessible("Let go"))
    }

    @Test fun answerCoversTheLearningScreenWithTheWordCard() { // DG-01
        val pending = LearningUiState.AnswerPending(header.copy(done = 1), card, answer, SpeechSlot("커피", available = false), isLast = false)
        compose.setContent { SignSwipeTheme { LearningContent(pending, LearningActions()) } }
        listOf("Learning · review tomorrow", "Ikseon-dong · Seoul", "커피", "Coffee", "A café sign. Step inside for a coffee.", "Got it, next sign")
            .forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        assertFalse("the answer replaces the question screen; no choice buttons under it", anywhere("Don’t know"))
        assertFalse(anywhere("What does this sign mean?"))
    }
}
