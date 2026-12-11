package com.koreansignswipe.streak

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** AC-27/28 on the real APK and Room: today's first choice starts the streak, Undo and Reset take it back. */
@HiltAndroidTest
class StreakFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun studyDays() = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning.state.studyDays }

    @Test fun homeShowsWeekAndTodayGoal() {
        compose.passOnboarding()
        compose.waitForText("Start a streak today")
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("2 / 10")
        assertEquals("the device's local day", mapOf(LocalDateKey.of(LocalDate.now()) to 1), studyDays())
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()
        compose.waitForText("1-day streak")
        compose.waitForText("Today 1 / 10 words")
        compose.onNodeWithText("9 to go").assertExists()
        compose.onNodeWithContentDescription("Studied 1 of 7 days this week").assertExists()

        compose.onNodeWithText("Continue learning").performClick()
        compose.waitForText("2 / 10")
        compose.onNodeWithText("Undo").performClick()
        compose.waitForText("1 / 10")
        assertEquals("the only choice of the day was undone", emptyMap<LocalDateKey, Int>(), studyDays())
    }

    @Test fun summaryShowsStreakAndGoal() {
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        repeat(10) { index ->
            compose.waitForText("${index + 1} / 10")
            compose.onNodeWithContentDescription("I know it").performClick()
        }
        compose.waitForText("1-day streak!")
        compose.waitForTextContaining("today’s goal met · 10 signs")
        assertEquals(mapOf(LocalDateKey.of(LocalDate.now()) to 10), studyDays())
        compose.onNodeWithContentDescription("Studied 1 of 7 days this week").assertExists()
    }

    @Test fun calendarAndResetAndTabsBack() { // settingsTabKeepsBackBehavior
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("2 / 10")
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()

        compose.onNodeWithContentDescription("1-day streak. Open your study calendar").performClick()
        compose.waitForText("Study streak")
        compose.onNodeWithText("1 day").assertExists()
        compose.onNodeWithText("Study 1 more sign tomorrow to make it 2.").assertExists()
        compose.onNodeWithContentDescription("${LocalDate.now().dayOfMonth}: 1 sign").assertExists()
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.waitForHome()

        compose.onNodeWithText("Settings").performClick()
        compose.waitForText("Reset learning progress")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForHome()

        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Reset learning progress").performScrollTo().performClick()
        compose.onNodeWithTag("confirm-reset").performClick()
        compose.waitForText("Learning progress reset.")
        assertEquals(emptyMap<LocalDateKey, Int>(), studyDays())
        compose.onNodeWithText("Learn").performClick()
        compose.waitForText("Start a streak today")
    }
}
