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

/**
 * FR-52~57, IN-11/13: one paid call per photo in one language, READ results saved once and shown as written,
 * no automatic re-calls, and a failed save retried without the interpreter.
 */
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

    private class Access(private val fixed: Boolean = false) : MissionAccessPort {
        var token = "fixture"
        override val bundled get() = fixed
        override suspend fun read() = if (fixed) "bundled" else token
        override suspend fun write(token: String) { this.token = token }
        override suspend fun clear() { token = "" }
    }

    class Signs : SavedSignsPort {
        val saved = linkedMapOf<String, Pair<SavedSign, ByteArray>>()
        var failing = false
        var attempts = 0
        override fun observe() = kotlinx.coroutines.flow.flowOf(saved.values.map { it.first })
        override suspend fun save(interpretation: SignInterpretation, photo: ByteArray, savedAtMs: Long): Boolean {
            attempts++
            if (failing || interpretation.status != SignReadStatus.READ) return false
            saved.getOrPut(interpretation.requestId) { SavedSign(interpretation, savedAtMs) to photo }
            return true
        }
        override suspend fun photo(requestId: String) = saved[requestId]?.second
        override suspend fun delete(requestId: String) { saved.remove(requestId) }
    }

    private class Harness(saved: SavedStateHandle = SavedStateHandle(), val signs: Signs = Signs(), bundled: Boolean = false) {
        val photos = Photos()
        val access = Access(bundled)
        val languages = FakeAppLanguagePort()
        val requests = mutableListOf<Pair<String, String>>()
        var gate: CompletableDeferred<Unit>? = null
        var answer: InterpretResult? = null
        val credits = com.koreansignswipe.fixtures.FakeCredits()
        val vm =
            InterpretViewModel(
                object : SignInterpreterPort {
                    override suspend fun interpret(requestId: String, language: String, photo: ByteArray, token: String): InterpretResult {
                        requests += requestId to language
                        gate?.await()
                        return answer ?: success(requestId, language = language)
                    }
                },
                photos,
                access,
                SequenceIds("req"),
                languages,
                saved,
                signs,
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
        fun success(id: String, status: SignReadStatus = SignReadStatus.READ, language: String = "en") =
            InterpretResult.Success(
                if (status == SignReadStatus.READ)
                    SignInterpretation(id, status, "본죽", "$language:Bonjuk, a porridge restaurant",
                        listOf(SignTerm("본죽", "$language:brand", true), SignTerm("죽", "$language:porridge", false)),
                        "$language:small restaurant", language, "sign-meaning-v1", "gpt-6.1-terra")
                else SignInterpretation(id, status, "", "", emptyList(), "", language, "sign-meaning-v1", "gpt-6.1-terra")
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
        assertEquals("본죽", state.result?.koreanText)
    }

    @Test
    fun theRequestGoesInTheAppLanguageAndARetryKeepsItsFirstLanguage() {
        val h = Harness()
        h.languages.choose(LanguageChoice.Explicit("zh-Hant"))
        h.preview()
        h.answer = InterpretResult.Error(MissionError.OFFLINE, true)
        h.send()
        assertEquals("zh-TW", h.requests.single().second)
        h.languages.choose(LanguageChoice.Explicit("ja"))
        h.answer = null
        h.vm.retry()
        assertEquals("same request, same language", h.requests[0], h.requests[1])
        h.preview()
        h.send()
        assertEquals("a new photo asks in the current language", "ja", h.requests[2].second)
        assertNotEquals(h.requests[1].first, h.requests[2].first)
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
    fun unreadableAndNoKoreanAskForANewPhotoAreNotSavedAndNeverCallAgainByThemselves() {
        for (status in listOf(SignReadStatus.UNREADABLE, SignReadStatus.NO_KOREAN)) {
            val h = Harness()
            h.preview()
            h.answer = success("x", status)
            h.send()
            main.advanceBy(60_000)
            h.vm.retry()
            val state = h.vm.uiState.value
            assertEquals(1, h.requests.size)
            assertEquals(status, state.result?.status)
            assertTrue("not charged is said", state.notCharged)
            assertTrue(h.signs.saved.isEmpty())
            assertEquals(SaveState.NONE, state.saved)
        }
    }

    @Test
    fun aReadSignIsSavedOnceWithItsPhotoAndSaysWhereItWent() {
        val signs = Signs()
        val saved = SavedStateHandle()
        val h = Harness(saved, signs)
        h.preview()
        h.send()
        assertEquals(SaveState.SAVED, h.vm.uiState.value.saved)
        val (sign, photo) = signs.saved.values.single()
        assertEquals(h.requests.single().first, sign.interpretation.requestId)
        assertEquals(42_000L, sign.savedAtMs)
        assertArrayEquals(byteArrayOf(1, 2), photo)
        val restored = Harness(saved, signs)
        assertEquals("a restored result is not saved twice", 1, signs.saved.size)
        assertEquals(SaveState.SAVED, restored.vm.uiState.value.saved)
        assertTrue(restored.requests.isEmpty())
    }

    @Test
    fun aFailedSaveIsNeverShownAsSavedAndIsRetriedWithoutTheInterpreter() {
        val h = Harness()
        h.signs.failing = true
        h.preview()
        h.send()
        assertEquals(SaveState.FAILED, h.vm.uiState.value.saved)
        assertNotNull("the paid result stays on screen", h.vm.uiState.value.result)
        h.signs.failing = false
        h.vm.retrySave()
        assertEquals(SaveState.SAVED, h.vm.uiState.value.saved)
        assertEquals(1, h.signs.saved.size)
        assertEquals("saving again never calls the interpreter", 1, h.requests.size)
    }

    @Test
    fun aResultRestoredAfterTheProcessDiedIsSavedWithoutAnotherCall() {
        val saved = SavedStateHandle()
        val first = Harness(saved)
        first.signs.failing = true
        first.preview()
        first.send()
        val restored = Harness(saved)
        assertTrue(restored.requests.isEmpty())
        assertEquals(InterpretStage.RESULT, restored.vm.uiState.value.stage)
        assertEquals(first.vm.uiState.value.result, restored.vm.uiState.value.result)
        assertEquals(SaveState.SAVED, restored.vm.uiState.value.saved)
        assertEquals(1, restored.signs.saved.size)
    }

    @Test
    fun languageChangeKeepsTheWordsAsWrittenWithoutAnotherCall() {
        val h = Harness()
        h.preview()
        h.send()
        h.languages.choose(LanguageChoice.Explicit("ja"))
        val state = h.vm.uiState.value
        assertEquals("en:Bonjuk, a porridge restaurant", state.result?.meaning)
        assertEquals("en", state.result?.language)
        assertEquals("ja", state.appLanguage)
        assertEquals(1, h.requests.size)
    }

    @Test
    fun aPhotoOnlyRestoreNeverSendsByItself() {
        val photoOnly = SavedStateHandle(mapOf("photo" to "photo-9", "request" to "req-9", "normalized" to true))
        val preview = Harness(photoOnly)
        assertTrue(preview.requests.isEmpty())
        assertEquals(InterpretStage.PREVIEW, preview.vm.uiState.value.stage)
        preview.send()
        assertEquals("the saved request ID is reused", "req-9", preview.requests.single().first)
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
        assertTrue("a late answer is not saved", h.signs.saved.isEmpty())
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

    @Test fun bundledAccessIsReadyAndHidesSetup() {
        val h = Harness(bundled = true)
        assertTrue(h.vm.uiState.value.accessBundled)
        assertTrue(h.vm.uiState.value.accessReady)
        assertFalse(Harness().vm.uiState.value.accessBundled)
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
