package com.koreansignswipe.bootstrap

import com.koreansignswipe.data.catalog.BundledCatalogAdapter
import com.koreansignswipe.data.storage.RoomLearningStore
import com.koreansignswipe.data.time.UuidGenerator
import com.koreansignswipe.domain.application.PreferencesCoordinator
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.IdGenerator
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The production graph injects the real Room stores and the bundled catalog (read-only smoke test). */
@HiltAndroidTest
class StorageWiringTest {
    @get:Rule val hilt = HiltAndroidRule(this)
    @Inject lateinit var learning: LearningStore
    @Inject lateinit var preferences: PreferencesStore
    @Inject lateinit var catalog: CatalogPort
    @Inject lateinit var ids: IdGenerator
    @Inject lateinit var coordinator: LearningCoordinator
    @Inject lateinit var sameCoordinator: LearningCoordinator

    @Test fun productionGraphUsesRoomAndBundledAssets() = runBlocking {
        hilt.inject()
        assertTrue(learning is RoomLearningStore)
        assertTrue("preferences go through the one coordinator (AUD-06)", preferences is PreferencesCoordinator)
        assertTrue(catalog is BundledCatalogAdapter)
        assertTrue(ids is UuidGenerator)
        assertSame("Undo lives in one process-wide coordinator", coordinator, sameCoordinator)
        assertTrue("${learning.read()}", learning.read() is ReadLearningResult.Loaded)
        assertTrue(preferences.observe().first() is PreferencesResult.Loaded)
        val cards = (catalog.readCards() as CatalogResult.Loaded).catalog.cards
        assertEquals(20, cards.size)
    }
}
