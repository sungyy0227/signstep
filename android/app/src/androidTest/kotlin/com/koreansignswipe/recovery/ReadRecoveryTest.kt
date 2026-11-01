package com.koreansignswipe.recovery

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.data.storage.LearningStateEntity
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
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

/** ER-05 / DB-11/12 on the real Room file: damaged learning is reported, kept, and replaced only by a confirmed reset. */
@HiltAndroidTest
class ReadRecoveryTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore
    @Inject lateinit var preferences: PreferencesStore
    @Inject lateinit var database: SignSwipeDatabase

    @Before fun inject() = hilt.inject()

    private fun damage() = runBlocking {
        database.learningDao().writeState(LearningStateEntity(revision = 40L, schemaVersion = 2, payloadJson = "{ not learning"))
    }

    @Test fun damagedLearningIsKeptUntilAConfirmedReset() {
        compose.passOnboarding()
        compose.startVisibleCategory("Travel & facilities")
        compose.waitForText("1 / 10")
        damage()
        compose.waitForText("Back to home") // the learning screen cannot read either
        compose.onNodeWithText("Back to home").performClick()
        compose.waitForText("Try again, or reset your learning progress to start over.")

        compose.onNodeWithText("Try again").performClick()
        compose.waitForText("We couldn’t open your progress.")
        assertEquals("Try again writes nothing over the damage",
            ReadLearningResult.Unavailable(StoreFailure.CORRUPTED), runBlocking { learning.read() })

        compose.onNodeWithText("Reset progress").performClick()
        compose.waitForText("Reset learning progress?")
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(runBlocking { learning.read() } is ReadLearningResult.Unavailable)

        compose.onNodeWithText("Reset progress").performClick()
        compose.waitForText("Reset learning progress?")
        compose.onNodeWithTag("confirm-reset").performClick()
        compose.waitForHome()
        val reset = runBlocking { learning.read() } as ReadLearningResult.Loaded
        assertEquals(LearningState.EMPTY, reset.learning.state)
        assertEquals("the revision keeps rising", 41L, reset.learning.revision)
        val prefs = runBlocking { preferences.observe().first() } as PreferencesResult.Loaded
        assertTrue("the guide is not shown again", prefs.preferences.onboardingComplete)
    }
}
