package com.koreansignswipe.mission

import androidx.lifecycle.SavedStateHandle
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.*
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.ui.mission.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MissionViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private class Store : MissionAttemptStore {
        val epoch = MutableStateFlow(0L)
        val attempts = mutableListOf<MissionAttempt>()
        var fail = false

        override suspend fun generation() = epoch.value

        override fun observeGeneration() = epoch

        override suspend fun commitOnce(
            attempt: MissionAttempt,
            expectedGeneration: Long,
        ): MissionCommit {
            if (expectedGeneration != epoch.value) return MissionCommit.STALE
            if (fail) return MissionCommit.FAILED
            if (attempts.any { it.evaluation.attemptId == attempt.evaluation.attemptId })
                return MissionCommit.ALREADY_SAVED
            attempts += attempt
            return MissionCommit.SAVED
        }
    }

    private class Photos : MissionPhotoPort {
        val deleted = mutableListOf<String>()
        var fail = false
        var normalizations = 0

        override suspend fun create() = "photo-key"

        override suspend fun normalize(key: String): ByteArray {
            normalizations++
            return if (fail) throw java.io.IOException() else byteArrayOf(1, 2)
        }

        override suspend fun read(key: String) = byteArrayOf(1, 2)

        override suspend fun delete(key: String) {
            deleted += key
        }

        override suspend fun prune() {}
    }

    private class Access(private val fixed: Boolean = false) : MissionAccessPort {
        var token = "fixture"
        override val bundled get() = fixed

        override suspend fun read() = if (fixed) "bundled" else token

        override suspend fun write(token: String) {
            this.token = token
        }

        override suspend fun clear() {
            token = ""
        }
    }

    private class Harness(saved: SavedStateHandle = SavedStateHandle(), deck: MissionDeckStore = MemoryMissionDeckStore(), val credits:com.koreansignswipe.fixtures.FakeCredits = com.koreansignswipe.fixtures.FakeCredits(), bundled: Boolean = false) {
        val store = Store()
        val photos = Photos()
        val access = Access(bundled)
        var calls = 0
        var gate: CompletableDeferred<Unit>? = null
        var verdict = MissionVerdict.MATCH
        var response: MissionEvaluationResult.Error? = null
        val attempts = mutableListOf<String>()
        val vm =
            MissionViewModel(
                object : MissionCatalogPort {
                    override suspend fun read(locale: String) =
                        listOf(
                            FieldMission(
                                "pharmacy",
                                "missions-v1",
                                "Buy medicine",
                                "약국",
                                "Pharmacy",
                            )
                        )
                },
                object : MissionJudgePort {
                    override suspend fun evaluate(
                        missionId: String,
                        missionVersion: String,
                        attemptId: String,
                        photo: ByteArray,
                        token: String,
                    ): MissionEvaluationResult {
                        calls++
                        attempts += attemptId
                        gate?.await()
                        return response
                            ?: MissionEvaluationResult.Success(
                                MissionEvaluation(
                                    attemptId,
                                    missionId,
                                    verdict,
                                    if (verdict == MissionVerdict.INSUFFICIENT)
                                        MissionReason.NOT_ENOUGH_EVIDENCE
                                    else MissionReason.MATCHED,
                                    "field-v1-draft",
                                    "jev-1.14.0",
                                )
                            )
                    }
                },
                store,
                photos,
                access,
                FixedClock(1000000000),
                LocalDateProvider.UTC,
                SequenceIds(),
                FakeAppLanguagePort(),
                saved,
                deck,
                credits,
                com.koreansignswipe.fixtures.FakeAds(credits),
            )

        fun preview() {
            vm.select("pharmacy")
            vm.takePhoto()
            vm.cameraLaunched()
            vm.cameraResult(true)
        }

        fun send() {
            vm.submit()
            vm.consent(true)
        }
    }

    @Test
    fun bundledAccessHidesSetupAndStaysReadyAfterReset() {
        val h = Harness(bundled = true)
        assertTrue(h.vm.uiState.value.accessBundled)
        assertTrue(h.vm.uiState.value.accessReady)
        h.store.epoch.value++
        assertTrue(h.vm.uiState.value.accessReady)
        assertFalse(Harness().vm.uiState.value.accessBundled)
    }

    @Test
    fun consentCancellationAndDuplicateClicksNeverDoubleSend() {
        val h = Harness()
        h.preview()
        h.vm.submit()
        assertEquals(0, h.calls)
        h.vm.consent(false)
        assertEquals(0, h.calls)
        h.gate = CompletableDeferred()
        h.send()
        h.vm.submit()
        assertEquals(1, h.calls)
        h.gate!!.complete(Unit)
        assertTrue(h.vm.uiState.value.saved)
        assertEquals(1, h.store.attempts.size)
    }

    @Test
    fun cameraCancelAndInvalidPhotoDoNotSubmit() {
        val h = Harness()
        h.vm.select("pharmacy")
        h.vm.takePhoto()
        h.vm.cameraResult(false)
        assertEquals(0, h.calls)
        assertNull(h.vm.uiState.value.preview)
        h.photos.fail = true
        h.preview()
        assertEquals(MissionError.INVALID_PHOTO, h.vm.uiState.value.error?.code)
        assertEquals(0, h.calls)
    }

    @Test
    fun insufficientDoesNotCreateLearningAttempt() {
        val h = Harness()
        h.verdict = MissionVerdict.INSUFFICIENT
        h.preview()
        h.send()
        assertEquals(0, h.store.attempts.size)
        assertEquals(MissionVerdict.INSUFFICIENT, h.vm.uiState.value.result?.verdict)
    }

    @Test
    fun saveRetryNeverCallsServerAgain() {
        val h = Harness()
        h.store.fail = true
        h.preview()
        h.send()
        assertEquals(MissionError.SAVE_FAILED, h.vm.uiState.value.error?.code)
        h.store.fail = false
        h.vm.retrySave()
        assertTrue(h.vm.uiState.value.saved)
        assertEquals(1, h.calls)
    }

    @Test
    fun exitAndResetDiscardLateResponses() {
        for (reset in listOf(false, true)) {
            val h = Harness()
            h.preview()
            h.gate = CompletableDeferred()
            h.send()
            if (reset) h.store.epoch.value++ else h.vm.leave()
            h.gate!!.complete(Unit)
            assertEquals(0, h.store.attempts.size)
            assertNull(h.vm.uiState.value.result)
        }
    }

    @Test
    fun recoverableFailureKeepsAttemptAndHonorsRetryAfter() {
        val h = Harness()
        h.response = MissionEvaluationResult.Error(MissionError.RATE_LIMITED, true, 2)
        h.preview()
        h.send()
        h.vm.retry()
        assertEquals(1, h.calls)
        main.advanceBy(2000)
        h.response = null
        h.vm.retry()
        assertEquals(2, h.calls)
        assertEquals(h.attempts[0], h.attempts[1])
    }

    @Test
    fun processRestorationDoesNotAutomaticallyUpload() {
        val state = SavedStateHandle()
        val h = Harness(state)
        h.preview()
        val other = Harness(state)
        assertEquals(0, other.calls)
        assertEquals(MissionStage.PREVIEW, other.vm.uiState.value.stage)
        assertNotNull(other.vm.uiState.value.preview)
    }

    @Test
    fun restorationMustNotRecompressThePhotoForAnExistingAttempt() {
        val state = SavedStateHandle()
        val h = Harness(state)
        h.preview()
        val other = Harness(state)
        assertEquals(0, other.photos.normalizations)
    }

    @Test
    fun processRestorationKeepsRateLimitAndTerminalFailure() {
        for (retryable in listOf(true, false)) {
            val state = SavedStateHandle()
            val h = Harness(state)
            h.response = MissionEvaluationResult.Error(MissionError.RATE_LIMITED, retryable, 30)
            h.preview()
            h.send()
            val other = Harness(state)
            assertEquals(retryable, other.vm.uiState.value.error?.retryable)
            assertEquals(30, other.vm.uiState.value.retrySeconds)
        }
    }

    @Test fun drawingAndPickingAreFreeAndANewViewModelRestoresTheMission() {
        val deck=MemoryMissionDeckStore();val first=Harness(deck=deck)
        first.vm.drawMission();first.vm.select("pharmacy")
        assertEquals(0,first.calls)
        val second=Harness(deck=deck)
        assertEquals(first.vm.uiState.value.selected?.id,second.vm.uiState.value.selected?.id)
        assertEquals(0,second.calls)
    }

    @Test fun exhaustedDoesNotSendMissionAndKeepsPhoto() {
        val h=Harness(credits=com.koreansignswipe.fixtures.FakeCredits(0));h.preview();h.send()
        assertEquals(0,h.calls);assertTrue(h.vm.scan.state.value.exhausted);assertNotNull(h.vm.uiState.value.preview)
    }

    @Test fun lostResponseCanRecoverTheSameRequestAtZeroBalance() {
        val h=Harness();h.preview();h.response=MissionEvaluationResult.Error(MissionError.TIMEOUT,true)
        h.credits.remaining=0;h.send();assertEquals(1,h.calls)
        h.response=null;h.vm.retry();assertEquals(2,h.calls);assertEquals(h.attempts[0],h.attempts[1])
    }

    @Test fun leavingDuringBalanceRefreshDiscardsLateMissionResult() {
        val h=Harness();h.preview();val gate=CompletableDeferred<Unit>();h.credits.gate=gate;h.send()
        assertEquals(1,h.calls);h.vm.leave();gate.complete(Unit)
        assertNull(h.vm.uiState.value.result);assertEquals(MissionStage.LIST,h.vm.uiState.value.stage)
    }

    @Test fun aSlowBalanceRefreshDoesNotDelayTheAnalysisResult() {
        val h=Harness();h.preview();h.credits.gate=CompletableDeferred<Unit>();h.send()
        assertNotNull(h.vm.uiState.value.result)
        h.credits.gate!!.complete(Unit)
    }
}
