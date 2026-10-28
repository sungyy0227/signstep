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
import com.koreansignswipe.data.interpret.ShopTaxonomyAdapter
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.ui.interpret.InterpretUiState
import com.koreansignswipe.ui.interpret.Result
import com.koreansignswipe.ui.theme.SignSwipeTheme
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

/** AC-42 on the device: the four result kinds with the bundled words, in Japanese at 200% and 320dp. */
class InterpretResultLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun interpretation(status: InterpretStatus, description: String? = null, level: DescriptionLevel? = null) =
        ShopInterpretation("id", status, description?.let { "RESTAURANT" }, description, level, "shop-taxonomy-v1", "gpt-6.1-terra")

    @Test
    fun theFourResultKindsReadDifferentlyInJapaneseAtTwoHundredPercent() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.JAPANESE) }
        val context = base.createConfigurationContext(config)
        val taxonomy = ShopTaxonomyAdapter { path -> base.assets.open(path).bufferedReader().use { it.readText() } }
        fun label(description: String) =
            (runBlocking { taxonomy.label("ja", "RESTAURANT", description) } as ShopLabelResult.Found).label
        val states =
            listOf(
                InterpretUiState(result = interpretation(InterpretStatus.IDENTIFIED, "KOREAN_PORRIDGE", DescriptionLevel.SPECIFIC), label = label("KOREAN_PORRIDGE"), savedToHistory = true),
                InterpretUiState(result = interpretation(InterpretStatus.IDENTIFIED, "RESTAURANT_GENERAL", DescriptionLevel.GENERAL), label = label("RESTAURANT_GENERAL")),
                InterpretUiState(result = interpretation(InterpretStatus.UNSUPPORTED), categories = runBlocking { taxonomy.categoryNames("ja") }),
                InterpretUiState(result = interpretation(InterpretStatus.INSUFFICIENT)),
            )
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, 2f),
            ) {
                SignSwipeTheme {
                    Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        states.forEach { Result(it) }
                    }
                }
            }
        }
        compose.onNodeWithText("韓国粥（チュク）の専門店").performScrollTo().assertIsDisplayed()
        // The category chip above the specific title, the general result's title, and the unsupported list.
        compose.onAllNodesWithText("飲食店").assertCountEquals(3)
        compose.onAllNodesWithTag("interpret-category").assertCountEquals(2)
        compose.onNodeWithText("写真からは詳しい種類まで分からないため", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("interpret-unsupported").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("説明できるお店の種類：").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("コンビニ").assertCountEquals(1)
        compose.onNodeWithTag("interpret-insufficient").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("一般的な特徴です", substring = true).assertCountEquals(2)
        // FR-42: only the saved result says where it went.
        compose.onAllNodesWithTag("interpret-saved").assertCountEquals(1)
        compose.onNodeWithText("単語帳の「お店」に保存しました").performScrollTo().assertIsDisplayed()
    }
}
