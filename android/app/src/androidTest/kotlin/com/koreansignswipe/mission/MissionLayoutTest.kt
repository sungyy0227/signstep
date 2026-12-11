package com.koreansignswipe.mission

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.ui.mission.*
import com.koreansignswipe.ui.theme.SignSwipeTheme
import java.io.ByteArrayOutputStream
import org.junit.Rule
import org.junit.Test

class MissionLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun busyPreviewAtTwoHundredPercentHasDisabledSubmitAndReadableActions() {
        val bitmap = Bitmap.createBitmap(320, 480, Bitmap.Config.ARGB_8888)
        val bytes =
            ByteArrayOutputStream()
                .apply { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, this) }
                .toByteArray()
        bitmap.recycle()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                SignSwipeTheme {
                    Column(
                        Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                    ) {
                        val state = MissionUiState(preview = bytes, busy = true, stage = MissionStage.UPLOADING)
                        MissionCaptureScreen(state)
                        MissionActions(state, {}, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose
            .onNodeWithTag("mission-submit")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
        compose.onNodeWithText("Retake").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun insufficientDoesNotRevealTheKoreanAnswer() {
        val mission = FieldMission("pharmacy", "missions-v1", "Buy medicine", "약국", "Pharmacy")
        val result =
            MissionEvaluation(
                "id",
                "pharmacy",
                MissionVerdict.INSUFFICIENT,
                MissionReason.LOW_CONFIDENCE,
                "field-v1-draft",
                "jev-1.14.0",
            )
        compose.setContent {
            SignSwipeTheme {
                Column {
                    MissionResultScreen(MissionUiState(selected = mission, result = result))
                }
            }
        }
        compose.onNodeWithText("Not enough evidence").assertIsDisplayed()
        compose.onNodeWithText("약국").assertDoesNotExist()
    }
    @Test
    fun japaneseResultAtTwoHundredPercentHasTextAndReachableActions() {
        val base = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val config = android.content.res.Configuration(base.resources.configuration).apply {
            setLocale(java.util.Locale.JAPANESE)
        }
        val context = base.createConfigurationContext(config)
        val result = MissionEvaluation("id", "pharmacy", MissionVerdict.INSUFFICIENT,
            MissionReason.NOT_ENOUGH_EVIDENCE, "field-v1-draft", "jev-1.14.0")
        compose.setContent {
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalContext provides context,
                androidx.compose.ui.platform.LocalConfiguration provides config,
                LocalDensity provides Density(1f, 2f),
            ) {
                SignSwipeTheme {
                    Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        val state = MissionUiState(result = result, stage = MissionStage.RESULT)
                        MissionResultScreen(state)
                        MissionActions(state, {}, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose.onNodeWithText("判断材料が足りません").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("撮り直す").performScrollTo().assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithTag("mission-result").assert(
            SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.LiveRegion,
                androidx.compose.ui.semantics.LiveRegionMode.Polite))
    }

    @Test
    fun beforeThePhotoTheHintButtonAnswerSlotTipAndTakePhotoShow() {
        val mission = FieldMission("pharmacy", "missions-v1", "Buy medicine", "약국", "Pharmacy")
        compose.setContent {
            SignSwipeTheme {
                Column {
                    val state = MissionUiState(selected = mission, stage = MissionStage.CAPTURE)
                    MissionCaptureScreen(state)
                    MissionActions(state, {}, {}, {}, {}, {}, {})
                }
            }
        }
        listOf("Need a hint?", "Your answer photo", "Make the sign’s letters sharp, and include a bit of the shop around it.",
            "Take photo", "Demo access")
            .forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithTag("mission-hint").assertHasClickAction()
    }

    @Test
    fun theHintRevealsOnlyTheSignsFirstLetter() {
        val mission = FieldMission("pharmacy", "missions-v1", "Buy medicine", "약국", "Pharmacy")
        compose.setContent {
            SignSwipeTheme { Column { MissionCaptureScreen(MissionUiState(selected = mission, stage = MissionStage.CAPTURE)) } }
        }
        compose.onNodeWithText("The sign starts with “약”").assertDoesNotExist()
        compose.onNodeWithTag("mission-hint").performClick()
        compose.onNodeWithText("The sign starts with “약”").assertIsDisplayed()
        compose.onNodeWithText("약국", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("mission-hint").assertDoesNotExist()
    }

    @Test
    fun aMatchShowsThePhotoTheWordAndItsMeaning() {
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream().apply { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, this) }.toByteArray()
        bitmap.recycle()
        val mission = FieldMission("pharmacy", "missions-v1", "Buy medicine", "약국", "Pharmacy")
        val result = MissionEvaluation("id", "pharmacy", MissionVerdict.MATCH, MissionReason.LOW_CONFIDENCE,
            "field-v1-draft", "jev-1.14.0")
        compose.setContent {
            SignSwipeTheme {
                Column(Modifier.width(360.dp)) {
                    MissionResultScreen(MissionUiState(selected = mission, result = result, preview = bytes, saved = true))
                }
            }
        }
        compose.onNodeWithContentDescription("Your photo").assertIsDisplayed()
        compose.onNodeWithText("Correct").assertIsDisplayed()
        compose.onNodeWithText("약국").assertIsDisplayed()
        compose.onNodeWithText("Pharmacy").assertIsDisplayed()
        compose.onNodeWithText("Saved to your study calendar").assertIsDisplayed()
    }

}
