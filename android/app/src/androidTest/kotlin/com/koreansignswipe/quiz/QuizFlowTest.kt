package com.koreansignswipe.quiz

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.StudyMethod
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** SC-11..13 on the real APK, bundled clues and Room (AC-31/32, MCQ-09/10/12). */
@HiltAndroidTest
class QuizFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun saved(): VersionedLearning = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
    private fun feedbackShown() = compose.onAllNodes(hasText("Correct") or hasText("Not quite")).fetchSemanticsNodes().isNotEmpty()

    private fun openQuiz() {
        compose.onNodeWithContentDescription("Quiz").performScrollTo().performClick()
        compose.waitForText("Read the English clue and pick the Korean word that fits.")
    }

    @Test fun instantAnswerIsSavedOnceAndCountsTheDay() {
        compose.passOnboarding()
        openQuiz()
        compose.onNodeWithText("10 questions · one per word").assertExists()
        compose.onNodeWithText("Mistakes").performClick()
        compose.waitForText("No mistakes to practise right now. Words you miss in a swipe or a quiz show up here while you are still learning them.")
        compose.onNodeWithText("Random").performClick()
        compose.onNodeWithText("Start quiz").performClick()
        compose.waitForText("1 / 10")
        compose.onNodeWithTag("quiz-option-0").performClick()
        compose.waitUntil(10_000) { feedbackShown() }
        compose.onNodeWithTag("quiz-option-1").performClick() // answered options take no second answer
        val state = saved().state
        assertEquals(1, state.history.size)
        assertEquals(StudyMethod.QUIZ, state.history.single().method)
        assertEquals("a quiz answer is a study day", mapOf(LocalDateKey.of(LocalDate.now()) to 1), state.studyDays)

        compose.onNodeWithText("Next question").performClick()
        compose.waitForText("2 / 10")
        compose.onNodeWithContentDescription("Leave quiz").performClick()
        compose.waitForText("Leave this quiz?")
        compose.onNodeWithText("Keep going").performClick()
        compose.waitForText("2 / 10")
        compose.onNodeWithContentDescription("Leave quiz").performClick()
        compose.onNodeWithText("Leave quiz").performClick()
        compose.waitForHome()
        assertEquals("the remaining questions saved nothing", 1, saved().state.history.size)
        compose.waitForText("Today 1 / 10 words")
    }

    @Test fun checkFirstSavesOnlyOnCheck() { // MCQ-12
        compose.passOnboarding()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Check first").performClick()
        compose.waitForText("Tap a choice, then press Check answer. You can change your choice before checking.")
        compose.onNodeWithText("Learn").performClick()
        compose.waitForHome()
        openQuiz()
        compose.onNodeWithText("Grading: Check first · change it in Settings.").assertExists()
        compose.onNodeWithText("Start quiz").performClick()
        compose.waitForText("1 / 10")
        compose.onNodeWithTag("quiz-option-2").performClick()
        compose.onNodeWithTag("quiz-option-3").performClick()
        compose.waitForIdle()
        assertEquals("a pick alone saves nothing", 0, saved().state.history.size)
        compose.onNodeWithText("Check answer").performClick()
        compose.waitUntil(10_000) { feedbackShown() }
        assertEquals(1, saved().state.history.size)
    }

    @Test fun finishingShowsTheResult() {
        compose.passOnboarding()
        openQuiz()
        compose.onNodeWithText("Category").performClick()
        compose.onNodeWithText("Culture & stays 3").performClick()
        compose.waitForText("Only 3 words available, so this quiz has 3 questions.")
        compose.onNodeWithText("Start quiz").performClick()
        repeat(3) { index ->
            compose.waitForText("${index + 1} / 3")
            compose.onNodeWithTag("quiz-option-0").performClick()
            compose.waitUntil(10_000) { feedbackShown() }
            compose.onNodeWithText(if (index == 2) "See results" else "Next question").performClick()
        }
        compose.waitForText("Quiz complete")
        compose.onNodeWithText("Accuracy").assertExists()
        assertEquals(3, saved().state.history.size)
        compose.onNodeWithText("Play again").performClick()
        compose.waitForText("Start quiz")
    }
}
