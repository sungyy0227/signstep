package com.koreansignswipe.interpret

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.MissionPrivacyPort
import com.koreansignswipe.domain.port.SavedSignsPort
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.waitForText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * FR-55/56/58 on the real APK and Room: a saved sign is listed under My words › Saved Signs, opens with its words as
 * written, can be deleted, and stays through a learning reset. Opening it needs no network and no access token.
 */
@HiltAndroidTest
class SavedSignsTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var signs: SavedSignsPort
    @Inject lateinit var privacy: MissionPrivacyPort

    private val id = "7a1c2d3e-4f50-4a6b-8c7d-8e9f0a1b2c3d"
    private val other = "8b2d3e4f-5061-4b7c-9d8e-9f0a1b2c3d4e"

    private fun photo(): ByteArray {
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 90, 200)) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    private fun sign(requestId: String, korean: String, meaning: String, language: String = "ja") =
        SignInterpretation(requestId, SignReadStatus.READ, korean, meaning,
            listOf(SignTerm(korean, "チェーン店の名前です。", true), SignTerm("죽", "お粥。", false)),
            "小さな飲食店のようです。", language, "sign-meaning-v1", "gpt-6.1-terra")

    @Before
    fun seed() = runBlocking {
        hilt.inject()
        signs.observe().first().forEach { signs.delete(it.interpretation.requestId) }
        assertTrue(signs.save(sign(id, "본죽", "お粥の専門店「本粥」です。"), photo(), System.currentTimeMillis()))
        assertTrue(signs.save(sign(other, "빵집", "パン屋です。"), photo(), System.currentTimeMillis() - 60_000))
    }

    private fun openSavedSigns() {
        compose.passOnboarding()
        compose.onNodeWithText("My words").performClick()
        compose.onNodeWithTag("records-section-signs").performClick()
        compose.waitForText("본죽")
    }

    @Test
    fun aSavedSignOpensAsWrittenAndCanBeDeletedAlone() {
        openSavedSigns()
        compose.onNodeWithText("Saved on this device only", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("본죽").performClick()
        compose.onNodeWithTag("sign-detail").assertExists()
        compose.onNodeWithTag("interpret-meaning").assertTextEquals("お粥の専門店「本粥」です。")
        compose.onAllNodesWithTag("interpret-term").assertCountEquals(2)
        compose.onNodeWithText("Name").assertExists()
        // FR-57: the app is in English, the words stay Japanese and say so.
        compose.onNodeWithTag("interpret-language").assertExists()
        compose.onNodeWithText("Interpreted in 日本語").assertExists()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Delete this sign?").assertExists()
        compose.onAllNodesWithText("Delete").filterToOne(hasClickAction()).performClick()
        compose.waitForText("빵집")
        compose.onNodeWithTag("records-section-signs").assertIsSelected()
        runBlocking {
            assertEquals(listOf(other), signs.observe().first().map { it.interpretation.requestId })
            assertNull(signs.photo(id))
            assertNotNull("the other sign keeps its photo", signs.photo(other))
        }
    }

    @Test
    fun backFromASavedSignReturnsToSavedSigns() {
        openSavedSigns()
        compose.onNodeWithText("본죽").performClick()
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.onNodeWithTag("saved-signs").assertExists()
        compose.onNodeWithTag("records-section-signs").assertIsSelected()
    }

    @Test
    fun aMissingPhotoIsSaidAndTheWordsStay() {
        val dir = java.io.File(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "signs")
        java.io.File(dir, "$id.jpg").delete()
        openSavedSigns()
        compose.onNodeWithText("본죽").performClick()
        compose.onNodeWithTag("sign-photo-missing").assertExists()
        compose.onNodeWithTag("interpret-meaning").assertTextEquals("お粥の専門店「本粥」です。")
    }

    @Test
    fun learningResetKeepsSavedSigns() = runBlocking {
        privacy.clear()
        assertEquals(2, signs.observe().first().size)
        assertNotNull(signs.photo(id))
    }
}
