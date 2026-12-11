package com.koreansignswipe.catalog

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** SC-06/SC-07 on the real APK and Room: My words, a filter, a detail and back, all without writing. */
@HiltAndroidTest
class RecordDetailTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun saved(): VersionedLearning = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }

    @Test fun emptyCollectionLeadsToLearning() {
        compose.passOnboarding()
        compose.onNodeWithText("My words").performClick()
        compose.waitForText("Your collection starts here.")
        compose.onNodeWithText("Start learning").performClick()
        compose.waitForHome()
    }

    @Test fun filterDetailAndBackWithoutWriting() {
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        compose.onNodeWithContentDescription("Don’t know — show the meaning").performClick()
        compose.waitForText("Got it, next sign")
        compose.onNodeWithText("Got it, next sign").performClick()
        compose.waitForText("2 / 10")
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("3 / 10")
        compose.onNodeWithContentDescription("Close learning").performClick()
        compose.waitForHome()

        compose.onNodeWithText("My words").performClick()
        compose.waitForText("All 2")
        val before = saved()
        compose.onNodeWithText("To review 1").performClick()
        compose.waitForText("게스트하우스")
        compose.onNodeWithText("Learning").assertExists()
        compose.onNodeWithText("게스트하우스").performClick()
        compose.waitForText("Guesthouse")
        compose.onNodeWithText("Memory level").assertExists()
        compose.onNodeWithText("About this scene").performScrollTo().performClick()
        compose.waitForText("Practice reading the Korean sign in this scene.")
        compose.onNodeWithText("AI-generated fictional storefront.").assertDoesNotExist()
        compose.onNodeWithText("AI-generated fictional Korean street scene for learning; not a photograph of a real business or location.").assertDoesNotExist()

        compose.onNodeWithContentDescription("Expand photo").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("photo-viewer")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Close photo").performClick()
        compose.waitForText("Guesthouse")

        compose.onNodeWithContentDescription("Go back").performClick()
        compose.waitForText("To review 1")
        compose.onNodeWithText("To review 1").assertIsSelected()
        assertEquals("looking writes nothing", before, saved())
    }
}
