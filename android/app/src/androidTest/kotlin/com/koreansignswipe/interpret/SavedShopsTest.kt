package com.koreansignswipe.interpret

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.MissionPrivacyPort
import com.koreansignswipe.domain.port.ShopHistoryPort
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** FR-42 on the real APK and Room: a saved shop is listed under My words › Shops, opens, and can be deleted. */
@HiltAndroidTest
class SavedShopsTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var history: ShopHistoryPort
    @Inject lateinit var privacy: MissionPrivacyPort

    private val id = "7a1c2d3e-4f50-4a6b-8c7d-8e9f0a1b2c3d"

    private fun photo(): ByteArray {
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 90, 200)) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    @Before
    fun seed() = runBlocking {
        hilt.inject()
        history.clear()
        assertTrue(history.save(
            ShopInterpretation(id, InterpretStatus.IDENTIFIED, "RESTAURANT", "KOREAN_PORRIDGE", DescriptionLevel.SPECIFIC, "shop-taxonomy-v1", "gpt-6.1-terra"),
            photo(), System.currentTimeMillis(),
        ))
    }

    @Test
    fun aSavedShopOpensAgainAndCanBeDeleted() {
        compose.passOnboarding()
        compose.onNodeWithText("My words").performClick()
        compose.onNodeWithTag("records-section-shops").performClick()
        compose.waitForText("Korean porridge restaurant")
        compose.onNodeWithText("Korean porridge restaurant").performClick()
        compose.onNodeWithTag("shop-detail").assertExists()
        compose.onNodeWithTag("interpret-description").assertTextContains("porridge", substring = true)
        compose.onNodeWithText("Restaurant").assertExists()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Delete this shop?").assertExists()
        compose.onAllNodesWithText("Delete").filterToOne(hasClickAction()).performClick()
        compose.waitForText("No saved shops yet")
        compose.onNodeWithTag("records-section-shops").assertIsSelected()
        assertTrue(runBlocking { history.observe().first().isEmpty() && history.photo(id) == null })
    }

    @Test
    fun backFromASavedShopReturnsToShops() {
        compose.passOnboarding()
        compose.onNodeWithText("My words").performClick()
        compose.onNodeWithTag("records-section-shops").performClick()
        compose.waitForText("Korean porridge restaurant")
        compose.onNodeWithText("Korean porridge restaurant").performClick()
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.onNodeWithTag("saved-shops").assertExists()
        compose.onNodeWithTag("records-section-shops").assertIsSelected()
    }

    @Test
    fun resetRemovesSavedShops() = runBlocking {
        privacy.clear()
        assertTrue(history.observe().first().isEmpty())
        assertTrue(history.photo(id) == null)
    }
}
