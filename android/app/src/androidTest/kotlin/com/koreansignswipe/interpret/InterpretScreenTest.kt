package com.koreansignswipe.interpret

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** FR-53 on the real APK: home opens the sign interpreter with its capture guidance, and Back returns home. */
@HiltAndroidTest
class InterpretScreenTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Before fun inject() = hilt.inject()

    @Test
    fun homeOpensTheInterpreterWithCaptureGuidance() {
        compose.passOnboarding()
        compose.onNodeWithTag("interpret-entry").performScrollTo().performClick()
        compose.waitForText("Make the sign’s letters sharp, and include a bit of the shop around it.")
        compose.onNodeWithText("Take photo").assertIsDisplayed()
        compose.onNodeWithTag("interpret-submit").assertDoesNotExist()
        compose.onNodeWithText("Good example").assertExists()
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.waitForHome()
    }
}
