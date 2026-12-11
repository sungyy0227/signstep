package com.koreansignswipe.guidance

import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.domain.port.FeatureGuideStore
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.ui.guidance.FeatureGuidesViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FeatureGuidesViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private class Store : FeatureGuideStore {
        val seen = mutableSetOf<FeatureGuide>()
        val writes = mutableListOf<FeatureGuide>()
        var readFails = false
        var writeFails = false
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun hasSeen(guide: FeatureGuide): Boolean {
            withContext(NonCancellable) { gate?.await() }
            if (readFails) error("unavailable")
            return guide in seen
        }
        override suspend fun markSeen(guide: FeatureGuide): Boolean {
            writes += guide
            if (!writeFails) seen += guide
            return !writeFails
        }
    }

    @Test fun everyGuideShowsOnceAndANewViewModelKeepsTheAcknowledgement() {
        val store = Store()
        FeatureGuide.entries.forEach { guide ->
            val vm = FeatureGuidesViewModel(store)
            vm.enter(guide)
            assertEquals(guide, vm.state.value.guide)
            vm.finish()
            assertNull(vm.state.value.guide)
            val reopened = FeatureGuidesViewModel(store)
            reopened.enter(guide)
            assertNull(reopened.state.value.guide)
        }
        assertEquals(FeatureGuide.entries.toSet(), store.seen)
    }

    @Test fun LeavingBeforeAcknowledgingDoesNotPretendItWasSeen() {
        val store = Store()
        val vm = FeatureGuidesViewModel(store)
        vm.enter(FeatureGuide.QUIZ)
        vm.leave(FeatureGuide.QUIZ)
        assertNull(vm.state.value.guide)
        assertTrue(store.seen.isEmpty())
        vm.enter(FeatureGuide.QUIZ)
        assertEquals(FeatureGuide.QUIZ, vm.state.value.guide)
    }

    @Test fun ALateReadCannotOpenAGuideOnAnotherScreen() {
        val store = Store().apply { gate = CompletableDeferred() }
        val vm = FeatureGuidesViewModel(store)
        vm.enter(FeatureGuide.QUIZ)
        vm.leave(FeatureGuide.QUIZ)
        store.gate!!.complete(Unit)
        main.advanceBy(1)
        assertNull(vm.state.value.guide)
        assertTrue(store.writes.isEmpty())
    }

    @Test fun LeavingAnOldSectionCannotCloseTheNewSectionGuide() {
        val vm = FeatureGuidesViewModel(Store())
        vm.enter(FeatureGuide.WORDS)
        vm.enter(FeatureGuide.SAVED_SIGNS)
        vm.leave(FeatureGuide.WORDS)
        assertEquals(FeatureGuide.SAVED_SIGNS, vm.state.value.guide)
    }

    @Test fun RepeatedDismissDoesNotWriteTwiceOrMarkAnotherFeature() {
        val store = Store()
        val vm = FeatureGuidesViewModel(store)
        vm.enter(FeatureGuide.QUIZ)
        vm.finish()
        vm.finish()
        assertEquals(listOf(FeatureGuide.QUIZ), store.writes)
        assertFalse(FeatureGuide.INTERPRET in store.seen)
    }

    @Test fun AReviewedGuideCanBeOpenedFromTheIndexWithoutEnteringTheFeature() {
        val store = Store().apply { seen += FeatureGuide.MISSIONS }
        val vm = FeatureGuidesViewModel(store)
        vm.openIndex()
        assertTrue(vm.state.value.indexOpen)
        vm.replay(FeatureGuide.MISSIONS)
        assertEquals(FeatureGuide.MISSIONS, vm.state.value.guide)
        assertFalse(vm.state.value.indexOpen)
        vm.finish()
        assertNull(vm.state.value.guide)
    }

    @Test fun AReadFailureDoesNotBlockTheFeature() {
        val vm = FeatureGuidesViewModel(Store().apply { readFails = true })
        vm.enter(FeatureGuide.QUIZ)
        assertNull(vm.state.value.guide)
    }

    @Test fun AWriteFailureStillDismissesAndSuppressesOnlyThisSession() {
        val store = Store().apply { writeFails = true }
        val vm = FeatureGuidesViewModel(store)
        vm.enter(FeatureGuide.INTERPRET)
        vm.finish()
        vm.leave(FeatureGuide.INTERPRET)
        vm.enter(FeatureGuide.INTERPRET)
        assertNull(vm.state.value.guide)
        val restarted = FeatureGuidesViewModel(store)
        restarted.enter(FeatureGuide.INTERPRET)
        assertEquals(FeatureGuide.INTERPRET, restarted.state.value.guide)
    }
}
