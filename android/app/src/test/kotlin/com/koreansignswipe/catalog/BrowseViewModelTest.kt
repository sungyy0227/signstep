package com.koreansignswipe.catalog

import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.SessionLifecycle
import com.koreansignswipe.domain.model.SessionMode
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.ui.catalog.BrowseViewModel
import com.koreansignswipe.ui.catalog.WordStatus
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import com.koreansignswipe.ui.navigation.Route
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** SC-03 All signs: fixed sets of 10 in ID order, free study of any set (SEL-10). */
class BrowseViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val now = 1_000_000_000L
    private val g01 = CardId("g01")
    private val g02 = CardId("g02")

    private fun record(id: CardId, level: Int, next: Long) = LearningRecord(id, level, next, next - 1, 0, 0, level <= 2)

    private class Harness(state: LearningState, now: Long) {
        val store = InMemoryLearningStore(VersionedLearning(0L, state))
        val app = AppCoordinator(store, FakePreferencesStore()).also { it.goHome() }
        val learning = LearningCoordinator(ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(now), SequenceIds()))
        val viewModel = BrowseViewModel(store, FixtureCatalog(), learning, app, FakeAppLanguagePort())
        val ui get() = viewModel.uiState.value
    }

    private fun harness(state: LearningState = LearningState.EMPTY) = Harness(state, now)

    @Test fun setsAreTenSevenThree() {
        val h = harness()
        h.viewModel.open(FixtureCards.FOOD)
        assertEquals(listOf("Food & cafés", "Shops & daily life", "Culture & stays"), h.ui.categories.map { it.name })
        assertEquals(listOf(10), h.ui.sets.map { it.words.size })
        h.viewModel.select(FixtureCards.SHOPS)
        assertEquals(listOf(7), h.ui.sets.map { it.words.size })
        h.viewModel.select(FixtureCards.PLACES)
        assertEquals(listOf("g15", "g18", "g20"), h.ui.sets.single().words.map { it.cardId.value })
    }

    @Test fun wordsShowStatusButNoMeaning() {
        val h = harness(LearningState(records = mapOf(g01 to record(g01, 3, now + 1_000), g02 to record(g02, 1, now + 1_000))))
        h.viewModel.open(FixtureCards.FOOD)
        val words = h.ui.sets.single().words
        assertEquals(listOf(WordStatus.KNOWN, WordStatus.REVIEW, WordStatus.NEW), words.take(3).map { it.status })
        assertEquals("커피", words.first().korean)
        assertFalse("the list never carries a meaning", h.ui.toString().contains("Meaning of"))
    }

    @Test fun browseIncludesNotYetDueKnown() { // SEL-10
        val h = harness(LearningState(records = mapOf(g01 to record(g01, 5, now + 30L * 86_400_000))))
        h.viewModel.open(FixtureCards.FOOD)
        h.viewModel.startSet(0)
        val session = h.store.snapshot.state.session!!
        assertEquals(SessionMode.BROWSE, session.mode)
        assertEquals("a known card before its date is still in the set", g01, session.cardIds.first())
        assertEquals(10, session.cardIds.size)
        assertEquals(Route.Learning(session.id), h.app.route.value)
    }

    @Test fun startSetWithActiveSessionAsksFirst() { // DG-02 shared with home
        val h = harness()
        runBlocking { h.learning.startSession(SessionRequest.NewInCategory(FixtureCards.PLACES)) }
        val active = h.store.snapshot.state.session!!.id
        h.viewModel.open(FixtureCards.FOOD)
        h.viewModel.startSet(0)
        assertTrue(h.ui.replacePrompt)
        h.viewModel.cancelReplace()
        assertFalse(h.ui.replacePrompt)
        assertEquals(active, h.store.snapshot.state.session!!.id)
        h.viewModel.startSet(0)
        h.viewModel.confirmReplace()
        val replaced = h.store.snapshot.state.session!!
        assertEquals(SessionMode.BROWSE, replaced.mode)
        assertEquals(SessionLifecycle.ACTIVE, replaced.lifecycle)
        assertEquals(Route.Learning(replaced.id), h.app.route.value)
    }
}
