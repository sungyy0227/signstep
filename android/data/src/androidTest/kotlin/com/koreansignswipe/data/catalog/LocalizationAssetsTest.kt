package com.koreansignswipe.data.catalog

import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** APK AssetManager reads only; no download or network source is used. */
class LocalizationAssetsTest {
    @Test fun installedAssetsProvideBothLanguagesWithoutDownloading() = runBlocking {
        val assets = AndroidAssetSource(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        val catalog = BundledCatalogAdapter(assets, Dispatchers.IO)
        val quiz = BundledQuizBankAdapter(assets, catalog, Dispatchers.IO)
        val cards = (catalog.readCards() as CatalogResult.Loaded).catalog.cards
        assertEquals(30, cards.size)
        for (tag in listOf("en", "ja", "zh-CN", "zh-TW")) {
            cards.forEach { card ->
                val result = catalog.readExplanation(card.id, LearnerLocale(tag)) as ExplanationResult.Found
                assertFalse(result.isFallback)
                assertEquals(tag, result.actual.language)
                assertTrue(result.explanation.context.isNotBlank())
            }
            assertFalse((catalog.readLabels(LearnerLocale(tag)) as LabelsResult.Found).isFallback)
            assertEquals(60, ((quiz.readBank(LearnerLocale(tag)) as QuizBankResult.Loaded).bank.items.size))
        }
    }
}
