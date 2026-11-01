package com.koreansignswipe.interpret

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.ui.interpret.InterpretUiState
import com.koreansignswipe.ui.interpret.Result
import com.koreansignswipe.ui.interpret.SaveState
import com.koreansignswipe.ui.theme.SignSwipeTheme
import java.util.Locale
import org.junit.Rule
import org.junit.Test

/**
 * FR-52~54/57 on the device: a read sign (saved, and failed to save), an unreadable photo and a photo without Korean
 * read differently in Japanese at 200% and 320dp, and a result written in another language says so.
 */
class InterpretResultLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun interpretation(status: SignReadStatus, language: String = "ja") =
        if (status == SignReadStatus.READ)
            SignInterpretation("id", status, "본죽", "お粥の専門店「本粥」です。",
                listOf(SignTerm("본죽", "チェーン店の名前です。", true), SignTerm("죽", "韓国のお粥。", false)),
                "小さな飲食店のようです。", language, "sign-meaning-v1", "gpt-6.1-terra")
        else SignInterpretation("id", status, "", "", emptyList(), "", language, "sign-meaning-v1", "gpt-6.1-terra")

    @Test
    fun theResultKindsReadDifferentlyInJapaneseAtTwoHundredPercent() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.JAPANESE) }
        val context = base.createConfigurationContext(config)
        var retried = 0
        val states =
            listOf(
                InterpretUiState(result = interpretation(SignReadStatus.READ), appLanguage = "ja", saved = SaveState.SAVED),
                InterpretUiState(result = interpretation(SignReadStatus.READ, "en"), appLanguage = "ja", saved = SaveState.FAILED),
                InterpretUiState(result = interpretation(SignReadStatus.UNREADABLE), appLanguage = "ja"),
                InterpretUiState(result = interpretation(SignReadStatus.NO_KOREAN), appLanguage = "ja"),
            )
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, 2f),
            ) {
                SignSwipeTheme {
                    Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        states.forEach { Result(it) { retried++ } }
                    }
                }
            }
        }
        compose.onAllNodesWithTag("interpret-korean").assertCountEquals(2)
        compose.onAllNodesWithText("お粥の専門店「本粥」です。").onFirst().performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithTag("interpret-term").assertCountEquals(4)
        compose.onAllNodesWithText("名前").assertCountEquals(2)
        compose.onAllNodesWithText("間違うこともある", substring = true).assertCountEquals(2)
        // FR-54: only the saved result says where it went; the failed one offers to save again.
        compose.onAllNodesWithTag("interpret-saved").assertCountEquals(1)
        compose.onNodeWithText("単語帳の「保存した看板」に保存しました").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("interpret-save-failed").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("もう一度保存する").performScrollTo().performClick()
        assert(retried == 1)
        // FR-57: only the English result says it was written in another language.
        compose.onAllNodesWithTag("interpret-language").assertCountEquals(1)
        compose.onNodeWithText("Englishで解釈").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("interpret-unreadable").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("interpret-no-korean").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("はっきりした文字").assertCountEquals(2)
    }
}
