package com.koreansignswipe.flow

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.fixtures.FixtureCards
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Phase 4 journeys on the real APK graph with an empty real Room database (FreshDatabaseModule). */
@HiltAndroidTest
class StartSessionTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore
    @Inject lateinit var preferences: PreferencesStore

    @Before fun inject() = hilt.inject()

    private fun saved(): VersionedLearning = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }

    private fun closeLearning() {
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()
    }

    @Test fun firstLaunchRequiresOnboardingSave() { // UI-01
        compose.waitForText("Read the sign.\nSwipe your answer.")
        assertEquals(false, runBlocking { (preferences.observe().first() as PreferencesResult.Loaded).preferences.onboardingComplete })
        compose.onNodeWithText("Start").performClick()
        compose.waitForHome()
        assertTrue(runBlocking { (preferences.observe().first() as PreferencesResult.Loaded).preferences.onboardingComplete })
    }

    @Test fun homeShowsCountsTenSevenThree() { // the chips carry each category's ready count
        compose.passOnboarding()
        compose.waitForText("Start a streak today")
        compose.onNodeWithText("Review 0").assertExists()
        // With nothing to review the tile still answers: an empty state, and the quiz as the next step.
        compose.onNodeWithText("Review 0").performScrollTo().performClick()
        compose.waitForText("Nothing to review yet")
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Nothing to review yet").assertDoesNotExist()
        compose.onNodeWithText("3 decks · 30 words").assertExists()
        listOf("Food & cafés" to "10", "Shops & daily life" to "10", "Travel & facilities" to "10").forEach { (name, ready) ->
            compose.onNode(hasContentDescription("Show $name") and hasAnyDescendant(hasText(ready)), useUnmergedTree = true).assertExists()
        }
        compose.onNodeWithContentDescription("Show Travel & facilities").performScrollTo().performClick()
        compose.waitForDescription("Start Travel & facilities")
    }

    @Test fun startOpensTheSavedFirstPhoto() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("scene-g01")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("1 / 10").assertIsDisplayed()
        val session = requireNotNull(saved().state.session)
        assertEquals(CardId("g01"), session.cardIds.first())
        assertEquals(SessionRequest.NewInCategory(FixtureCards.FOOD), session.origin)
    }

    @Test fun continueKeepsFixedOrder() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        val started = saved()
        closeLearning()
        compose.waitForText("Food & cafés · word 1 of 10")
        compose.onNodeWithText("Continue learning").performClick()
        compose.waitForText("1 / 10")
        assertTrue(compose.onAllNodes(hasTestTag("scene-g01")).fetchSemanticsNodes().isNotEmpty())
        assertEquals("Continue reopens the saved session without a new write", started, saved())
    }

    @Test fun replaceCancelPreservesSession() { // DG-02 on the real database, UND-09
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        val food = saved()
        closeLearning()

        // While a session is active the home shows only Continue learning; another start comes from All signs.
        compose.startFirstSetOf("Shops & daily life")
        compose.waitForText("You have a session in progress.")
        compose.onNodeWithText("Cancel").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("You have a session in progress.")).fetchSemanticsNodes().isEmpty() }
        assertEquals("Cancel keeps the active session", food, saved())

        compose.onNodeWithText("Start this set").performScrollTo().performClick() // still on All signs after Cancel
        compose.waitForText("Continue session")
        compose.onNodeWithText("Continue session").performClick()
        compose.waitForText("1 / 10")
        assertTrue(compose.onAllNodes(hasTestTag("scene-g01")).fetchSemanticsNodes().isNotEmpty())
        assertEquals("Continue keeps the active session", food, saved())
        closeLearning()

        compose.startFirstSetOf("Shops & daily life")
        compose.waitForText("Start new session")
        compose.onNodeWithText("Start new session").performClick()
        compose.waitForText("1 / 10")
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("scene-g11")).fetchSemanticsNodes().isNotEmpty() }
        val shops = saved()
        assertEquals(SessionRequest.Browse(FixtureCards.SHOPS, 0), shops.state.session?.origin)
        assertEquals(food.revision + 1, shops.revision)
        assertEquals(food.state.records, shops.state.records)
    }
}
