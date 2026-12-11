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
        compose.waitForText("Snap one sign to get its words, meaning, and context.")
        compose.onNodeWithText("Take photo").assertIsDisplayed()
        compose.onNodeWithTag("interpret-submit").assertDoesNotExist()
        compose.onNodeWithText("Good example").assertExists()
        // The example shows every part of a result: the sign, its meaning, the words and the context.
        listOf("빵집", "Bakery, a shop that sells bread and baked treats.", "Bread", "Shop, house",
            "Bread is on display in the front window.", "One main sign", "Sharp letters", "Shop around it")
            .forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.waitForHome()
    }
}
