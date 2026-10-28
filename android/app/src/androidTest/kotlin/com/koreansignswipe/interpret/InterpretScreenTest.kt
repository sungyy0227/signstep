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

/** AC-41 on the real APK: home opens the interpreter with its capture guidance, and Back returns home. */
@HiltAndroidTest
class InterpretScreenTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Before fun inject() = hilt.inject()

    @Test
    fun homeOpensTheInterpreterWithCaptureGuidance() {
        compose.passOnboarding()
        compose.onNodeWithTag("interpret-entry").performScrollTo().performClick()
        compose.waitForText("Photograph one shop at a time, with its sign and storefront together in the picture.")
        compose.onNodeWithText("Take photo").assertIsDisplayed()
        compose.onNodeWithTag("interpret-submit").assertDoesNotExist()
        compose.onNodeWithText("Good example").assertExists()
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.waitForHome()
    }
}
