package com.koreansignswipe.flow

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.rules.ActivityScenarioRule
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

    private fun passOnboarding() {
        compose.waitForText("Read the sign.\nSwipe your answer.")
        compose.onNodeWithText("Start").performClick()
        compose.waitForText("Pick a place to explore")
    }

    private fun startVisibleCategory(name: String) {
        // With the Continue banner the controls sit below the fold, as in the prototype.
        compose.onNodeWithContentDescription("Show $name").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("Start $name")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Start $name").performScrollTo().performClick()
    }

    private fun closeLearning() {
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForText("Pick a place to explore")
    }

    @Test fun firstLaunchRequiresOnboardingSave() { // UI-01
        compose.waitForText("Read the sign.\nSwipe your answer.")
        assertEquals(false, runBlocking { (preferences.observe().first() as PreferencesResult.Loaded).preferences.onboardingComplete })
        compose.onNodeWithText("Start").performClick()
        compose.waitForText("Pick a place to explore")
        assertTrue(runBlocking { (preferences.observe().first() as PreferencesResult.Loaded).preferences.onboardingComplete })
    }

    @Test fun homeShowsCountsTenSevenThree() {
        passOnboarding()
        compose.onNodeWithText("0 learned · 0 to review · 20 new").assertIsDisplayed()
        compose.waitForText("0 of 10 learned · 10 ready")
        compose.onNodeWithContentDescription("Show Shops & daily life").performClick()
        compose.waitForText("0 of 7 learned · 7 ready")
        compose.onNodeWithContentDescription("Show Culture & stays").performClick()
        compose.waitForText("0 of 3 learned · 3 ready")
        compose.onNodeWithText("3 of 3").assertIsDisplayed()
    }

    @Test fun startOpensTheSavedFirstPhoto() {
        passOnboarding()
        startVisibleCategory("Food & cafés")
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("scene-g01")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("1 / 10").assertIsDisplayed()
        val session = requireNotNull(saved().state.session)
        assertEquals(CardId("g01"), session.cardIds.first())
        assertEquals(SessionRequest.NewInCategory(FixtureCards.FOOD), session.origin)
    }

    @Test fun continueKeepsFixedOrder() {
        passOnboarding()
        startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        val started = saved()
        closeLearning()
        compose.waitForText("Food & cafés · 0 of 10 completed")
        compose.onNodeWithText("Continue").performClick()
        compose.waitForText("1 / 10")
        assertTrue(compose.onAllNodes(hasTestTag("scene-g01")).fetchSemanticsNodes().isNotEmpty())
        assertEquals("Continue reopens the saved session without a new write", started, saved())
    }

    @Test fun replaceCancelPreservesSession() { // DG-02 on the real database, UND-09
        passOnboarding()
        startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        val food = saved()
        closeLearning()

        startVisibleCategory("Shops & daily life")
        compose.waitForText("You have a session in progress.")
        compose.onNodeWithText("Cancel").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("You have a session in progress.")).fetchSemanticsNodes().isEmpty() }
        assertEquals("Cancel keeps the active session", food, saved())

        startVisibleCategory("Shops & daily life")
        compose.waitForText("Continue session")
        compose.onNodeWithText("Continue session").performClick()
        compose.waitForText("1 / 10")
        assertTrue(compose.onAllNodes(hasTestTag("scene-g01")).fetchSemanticsNodes().isNotEmpty())
        assertEquals("Continue keeps the active session", food, saved())
        closeLearning()

        startVisibleCategory("Shops & daily life")
        compose.waitForText("Start new session")
        compose.onNodeWithText("Start new session").performClick()
        compose.waitForText("1 / 7")
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("scene-g11")).fetchSemanticsNodes().isNotEmpty() }
        val shops = saved()
        assertEquals(SessionRequest.NewInCategory(FixtureCards.SHOPS), shops.state.session?.origin)
        assertEquals(food.revision + 1, shops.revision)
        assertEquals(food.state.records, shops.state.records)
    }
}

fun <A : ComponentActivity> AndroidComposeTestRule<ActivityScenarioRule<A>, A>.waitForText(text: String) =
    waitUntil(10_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
