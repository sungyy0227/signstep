package com.koreansignswipe.mission

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class MissionEntryTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeOpensOfflineMissionCatalogAndAccessSetup() {
        compose.passOnboarding()
        compose.onNodeWithText("Field missions").performScrollTo().performClick()
        compose.onNodeWithTag("mission-pick").performScrollTo().performClick()
        compose.waitForText("Internet required")
        compose.onNodeWithTag("mission-pharmacy").performScrollTo().performClick()
        compose.waitForText("Take photo")
        compose.onNodeWithText("약국").assertDoesNotExist()
        // The access line sits in the fixed action area above Take photo, not in the scrolling content.
        compose.onNodeWithText("Demo access").assertIsDisplayed().performClick()
        compose.waitForText("Access token")
    }

    @Test
    fun activityStartCleansOldPhotosWithoutOpeningMissions() {
        val file =
            java.io.File(
                compose.activity.cacheDir,
                "missions/00000000-0000-4000-8000-000000000000.jpg",
            )
        file.parentFile!!.mkdirs()
        file.writeText("old capture")
        file.setLastModified(System.currentTimeMillis() - 25 * 60 * 60 * 1000)
        compose.activityRule.scenario.recreate()
        compose.waitUntil(3000) { !file.exists() }
    }
}
