package com.koreansignswipe.interpret

import androidx.lifecycle.SavedStateHandle
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.*
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.platform.locale.LanguageChoice
import com.koreansignswipe.ui.interpret.*
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** FR-37/38/41, IN-07: one paid call per photo, results only from bundled words, no automatic re-calls. */
class InterpretViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private class Photos : MissionPhotoPort {
        val deleted = mutableListOf<String>()
        var created = 0
        override suspend fun create() = "photo-${++created}"
        override suspend fun normalize(key: String) = byteArrayOf(1, 2)
        override suspend fun read(key: String) = byteArrayOf(1, 2)
        override suspend fun delete(key: String) { deleted += key }
        override suspend fun prune() {}
    }

    private class Access : MissionAccessPort {
        var token = "fixture"
        override suspend fun read() = token
        override suspend fun write(token: String) { this.token = token }
        override suspend fun clear() { token = "" }
    }

    private class Taxonomy : ShopTaxonomyPort {
        var known = true
        override suspend fun version() = "shop-taxonomy-v1"
        override suspend fun label(locale: String, categoryId: String, descriptionId: String) =
            if (!known) ShopLabelResult.Unknown
            else ShopLabelResult.Found(ShopLabel("$locale:$categoryId", "$locale:title:$descriptionId", "$locale:$descriptionId", false))
        override suspend fun categoryNames(locale: String) = listOf("$locale:Restaurant", "$locale:Cafe")
    }

    private class History : ShopHistoryPort {
        val saved = linkedMapOf<String, Pair<SavedShop, ByteArray>>()
        override fun observe() = kotlinx.coroutines.flow.flowOf(saved.values.map { it.first })
        override suspend fun save(interpretation: ShopInterpretation, photo: ByteArray, savedAtMs: Long): Boolean {
            if (interpretation.status != InterpretStatus.IDENTIFIED) return false
            saved.getOrPut(interpretation.requestId) { SavedShop(interpretation, savedAtMs) to photo }
            return true
        }
        override suspend fun photo(requestId: String) = saved[requestId]?.second
        override suspend fun delete(requestId: String) { saved.remove(requestId) }
        override suspend fun clear() = saved.clear()
    }

    private class Harness(saved: SavedStateHandle = SavedStateHandle(), val history: History = History()) {
        val photos = Photos()
        val access = Access()
        val taxonomy = Taxonomy()
        val languages = FakeAppLanguagePort()
        val requests = mutableListOf<String>()
        var gate: CompletableDeferred<Unit>? = null
        var answer: InterpretResult? = null
        val credits=com.koreansignswipe.fixtures.FakeCredits()
        val vm =
            InterpretViewModel(
                object : SignInterpreterPort {
                    override suspend fun interpret(requestId: String, taxonomyVersion: String, photo: ByteArray, token: String): InterpretResult {
                        requests += requestId
                        assertEquals("shop-taxonomy-v1", taxonomyVersion)
                        gate?.await()
                        return answer ?: success(requestId)
                    }
                },
                taxonomy,
                photos,
                access,
                SequenceIds("req"),
                languages,
                saved,
                history,
                { 42_000L },
                credits,
                com.koreansignswipe.fixtures.FakeAds(credits),
            )

        fun preview() {
            vm.takePhoto()
            vm.cameraLaunched()
            vm.cameraResult(true)
        }

        fun send() {
            vm.submit()
            vm.consent(true)
        }
    }

    companion object {
        fun success(id: String, status: InterpretStatus = InterpretStatus.IDENTIFIED, description: String = "KOREAN_PORRIDGE") =
            InterpretResult.Success(
                ShopInterpretation(
                    id,
                    status,
                    "RESTAURANT".takeIf { status == InterpretStatus.IDENTIFIED },
                    description.takeIf { status == InterpretStatus.IDENTIFIED },
                    DescriptionLevel.SPECIFIC.takeIf { status == InterpretStatus.IDENTIFIED },
                    "shop-taxonomy-v1",
                    "gpt-6.1-terra",
                )
            )
    }

    @Test
    fun duplicateTapsAndConsentRefusalNeverSendTwice() {
        val h = Harness()
        h.preview()
        h.vm.submit()
        h.vm.consent(false)
        assertTrue("refused consent sends nothing", h.requests.isEmpty())
        h.gate = CompletableDeferred()
        h.send()
        h.vm.submit()
        h.vm.submit()
        assertEquals(1, h.requests.size)
        assertEquals(InterpretStage.UPLOADING, h.vm.uiState.value.stage)
        h.gate!!.complete(Unit)
        val state = h.vm.uiState.value
        assertEquals(InterpretStage.RESULT, state.stage)
        assertEquals(ShopLabel("en:RESTAURANT", "en:title:KOREAN_PORRIDGE", "en:KOREAN_PORRIDGE", false), state.label)
    }

    @Test
    fun retryReusesTheRequestIdAndANewPhotoGetsANewOne() {
        val h = Harness()
        h.preview()
        h.answer = InterpretResult.Error(MissionError.OFFLINE, true)
        h.send()
        val failed = h.vm.uiState.value
        assertEquals(InterpretStage.PREVIEW, failed.stage)
        assertNull("a network error is never a result", failed.result)
        assertEquals(MissionError.OFFLINE, failed.error?.code)
        h.answer = null
        h.vm.retry()
        assertEquals(h.requests[0], h.requests[1])
        h.preview()
        h.send()
        assertNotEquals(h.requests[1], h.requests[2])
        assertEquals(listOf("photo-1"), h.photos.deleted)
    }

    @Test
    fun insufficientAsksForANewPhotoAndNeverCallsAgainByItself() {
        val h = Harness()
        h.preview()
        h.answer = success("x", InterpretStatus.INSUFFICIENT)
        h.send()
        main.advanceBy(60_000)
        h.vm.retry()
        val state = h.vm.uiState.value
        assertEquals(1, h.requests.size)
        assertEquals(InterpretStatus.INSUFFICIENT, state.result?.status)
        assertNull(state.label)
    }

    @Test
    fun anIdTheBundleDoesNotKnowIsAnErrorNotAnotherDescription() {
        val h = Harness()
        h.taxonomy.known = false
        h.preview()
        h.send()
        val state = h.vm.uiState.value
        assertNull(state.result)
        assertNull(state.label)
        assertEquals(MissionError.INVALID_RESPONSE, state.error?.code)
        assertFalse("not retryable: the same request would return the same IDs", state.error!!.retryable)
    }

    @Test
    fun languageChangeRelabelsWithoutAnotherCall() {
        val h = Harness()
        h.preview()
        h.send()
        h.languages.choose(LanguageChoice.Explicit("ja"))
        assertEquals("ja:KOREAN_PORRIDGE", h.vm.uiState.value.label?.description)
        assertEquals(1, h.requests.size)
    }

    @Test
    fun restoredResultOrPhotoNeverSendsAgain() {
        val saved = SavedStateHandle()
        val first = Harness(saved)
        first.preview()
        first.send()
        val restored = Harness(saved)
        assertTrue(restored.requests.isEmpty())
        assertEquals(InterpretStage.RESULT, restored.vm.uiState.value.stage)
        assertEquals("en:KOREAN_PORRIDGE", restored.vm.uiState.value.label?.description)

        val photoOnly = SavedStateHandle(mapOf("photo" to "photo-9", "request" to "req-9", "normalized" to true))
        val preview = Harness(photoOnly)
        assertTrue(preview.requests.isEmpty())
        assertEquals(InterpretStage.PREVIEW, preview.vm.uiState.value.stage)
        preview.send()
        assertEquals("the saved request ID is reused", listOf("req-9"), preview.requests)
    }

    @Test
    fun leavingDiscardsALateAnswerAndThePhoto() {
        val h = Harness()
        h.preview()
        h.gate = CompletableDeferred()
        h.send()
        h.vm.leave()
        h.gate!!.complete(Unit)
        val state = h.vm.uiState.value
        assertEquals(InterpretStage.CAPTURE, state.stage)
        assertNull(state.result)
        assertEquals(listOf("photo-1"), h.photos.deleted)
    }

    @Test
    fun noAccessMeansNoCall() {
        val h = Harness()
        h.access.token = ""
        h.preview()
        h.send()
        assertTrue(h.requests.isEmpty())
        assertEquals(MissionError.ACCESS_REQUIRED, h.vm.uiState.value.error?.code)
    }

    @Test
    fun anExplainedShopIsSavedOnceWithItsPhoto() {
        val history = History()
        val saved = SavedStateHandle()
        val h = Harness(saved, history)
        h.preview()
        h.send()
        assertTrue("the result says where it went", h.vm.uiState.value.savedToHistory)
        val (shop, photo) = history.saved.values.single()
        assertEquals(h.requests.single(), shop.interpretation.requestId)
        assertEquals(42_000L, shop.savedAtMs)
        assertArrayEquals(byteArrayOf(1, 2), photo)
        val restored = Harness(saved, history)
        assertEquals("a restored result is not saved twice", 1, history.saved.size)
        assertTrue(restored.vm.uiState.value.savedToHistory)
        assertTrue(restored.requests.isEmpty())
    }

    @Test
    fun onlyAShownExplanationIsSaved() {
        for (answer in listOf(success("u", InterpretStatus.UNSUPPORTED), success("i", InterpretStatus.INSUFFICIENT))) {
            val h = Harness()
            h.answer = answer
            h.preview()
            h.send()
            assertTrue(h.history.saved.isEmpty())
            assertFalse(h.vm.uiState.value.savedToHistory)
        }
        val unknown = Harness()
        unknown.taxonomy.known = false
        unknown.preview()
        unknown.send()
        assertTrue("an ID the bundle cannot show is never kept", unknown.history.saved.isEmpty())
    }

    @Test fun exhaustedDoesNotSendInterpretationAndKeepsPhoto() {
        val h=Harness();h.credits.remaining=0
        kotlinx.coroutines.runBlocking { h.vm.scan.refresh() }
        h.preview();h.send()
        assertTrue(h.requests.isEmpty());assertTrue(h.vm.scan.state.value.exhausted);assertNotNull(h.vm.uiState.value.preview)
    }

    @Test fun leavingDuringBalanceRefreshDiscardsLateInterpretation() {
        val h=Harness();h.preview();val gate=CompletableDeferred<Unit>();h.credits.gate=gate;h.send()
        assertEquals(1,h.requests.size);h.vm.leave();gate.complete(Unit)
        assertNull(h.vm.uiState.value.result);assertEquals(InterpretStage.CAPTURE,h.vm.uiState.value.stage)
    }

    @Test fun aSlowBalanceRefreshDoesNotDelayTheAnalysisResult() {
        val h=Harness();h.preview();h.credits.gate=CompletableDeferred<Unit>();h.send()
        assertNotNull(h.vm.uiState.value.result)
        h.credits.gate!!.complete(Unit)
    }
}
