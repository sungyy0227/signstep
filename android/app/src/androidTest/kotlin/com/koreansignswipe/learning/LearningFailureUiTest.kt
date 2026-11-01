package com.koreansignswipe.learning

import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.flow.containsAnywhere
import com.koreansignswipe.ui.learning.Answer
import com.koreansignswipe.ui.learning.DeckCard
import com.koreansignswipe.ui.learning.LearningActions
import com.koreansignswipe.ui.learning.LearningContent
import com.koreansignswipe.ui.learning.LearningFailure
import com.koreansignswipe.ui.learning.LearningUiState
import com.koreansignswipe.ui.learning.SessionHeader
import com.koreansignswipe.ui.learning.SpeechSlot
import com.koreansignswipe.ui.theme.SignSwipeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** ER-01/ER-02 as rendered: a failed save never shows the answer and never confirms it. */
class LearningFailureUiTest {
    @get:Rule val compose = createComposeRule()

    private val header = SessionHeader("Food & cafés", index = 1, total = 10, done = 0)
    private val card = DeckCard(CardId("g01"), AssetId("g01"), "Ikseon-dong · Seoul")

    @Test fun readFailureOffersRetryWithoutLeavingTheLearningScreen() {
        var retried = false
        var closed = false
        compose.setContent {
            SignSwipeTheme { LearningContent(LearningUiState.ReadFailure,
                LearningActions(retry = { retried = true }, close = { closed = true })) }
        }
        compose.onNodeWithText("Retry").performClick()
        assertTrue(retried)
        org.junit.Assert.assertFalse(closed)
        compose.onNodeWithText("Back to home").performClick()
        assertTrue(closed)
    }

    @Test fun missingExplanationDisablesConfirmationAndOffersRetryAndUndo() {
        var retried = false
        var undone = false
        val pending = LearningUiState.AnswerPending(header.copy(done = 1), card, Answer("커피", null, null),
            SpeechSlot("커피", available = false), isLast = false, canUndo = true)
        compose.setContent { SignSwipeTheme { LearningContent(pending, LearningActions(retry = { retried = true }, undo = { undone = true })) } }
        compose.onNodeWithText("Got it, next sign").assertIsNotEnabled()
        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithText("Undo this swipe").performClick()
        assertTrue(retried)
        assertTrue(undone)
    }

    @Test fun fallbackNoticeIsVisibleOnTheAnswer() {
        val pending = LearningUiState.AnswerPending(header.copy(done = 1), card, Answer("커피", "Coffee", "A café sign.", true),
            SpeechSlot("커피", available = false), isLast = false)
        compose.setContent { SignSwipeTheme { LearningContent(pending, LearningActions()) } }
        compose.onNodeWithText("This explanation is shown in English.").assertIsDisplayed()
    }

    @Test fun failedChoiceKeepsTheQuestionAndHidesTheAnswer() {
        compose.setContent {
            SignSwipeTheme { LearningContent(LearningUiState.Question(header, listOf(card), failure = LearningFailure.CLASSIFY), LearningActions()) }
        }
        compose.onNodeWithText("Couldn’t save your choice.").assertIsDisplayed()
        compose.onNodeWithText("1 / 10").assertIsDisplayed()
        compose.onNodeWithContentDescription("Don’t know — show the meaning").assertIsNotEnabled()
        compose.onNodeWithContentDescription("I know it").assertIsNotEnabled()
        assertTrue(compose.onAllNodes(containsAnywhere("Learning · review tomorrow"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun failedConfirmationKeepsTheAnswerOpen() {
        val pending = LearningUiState.AnswerPending(header.copy(done = 1), card, Answer("커피", "Coffee", "A café sign."),
            SpeechSlot("커피", available = false), isLast = false, failure = LearningFailure.ACKNOWLEDGE)
        compose.setContent { SignSwipeTheme { LearningContent(pending, LearningActions()) } }
        compose.onNodeWithText("Couldn’t save your answer confirmation.").assertIsDisplayed()
        compose.onNodeWithText("Coffee").assertIsDisplayed()
        compose.onNodeWithText("Got it, next sign").assertIsNotEnabled()
        compose.onNodeWithText("Audio unavailable").assertIsDisplayed()
    }
}
