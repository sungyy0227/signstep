package com.koreansignswipe.ui.mission

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.*
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.learnerLocales
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class MissionStage {
    LIST,
    CAPTURE,
    PREVIEW,
    UPLOADING,
    RESULT,
}

data class MissionUiState(
    val missions: List<FieldMission> = emptyList(),
    val selected: FieldMission? = null,
    val stage: MissionStage = MissionStage.LIST,
    val photoKey: String? = null,
    val preview: ByteArray? = null,
    val launchCamera: Boolean = false,
    val busy: Boolean = false,
    val consent: Boolean = false,
    val askConsent: Boolean = false,
    val accessReady: Boolean = false,
    /** The build carries its token: no access setup is shown. */
    val accessBundled: Boolean = false,
    val error: MissionEvaluationResult.Error? = null,
    val result: MissionEvaluation? = null,
    val saved: Boolean = false,
    val retrySeconds: Int = 0,
    val confirmLeave: Boolean = false,
    val notCharged: Boolean = false,
)

@dagger.hilt.android.lifecycle.HiltViewModel
class MissionViewModel
@javax.inject.Inject
constructor(
    private val catalog: MissionCatalogPort,
    private val judge: MissionJudgePort,
    private val store: MissionAttemptStore,
    private val photos: MissionPhotoPort,
    private val access: MissionAccessPort,
    private val clock: EpochClock,
    private val dates: LocalDateProvider,
    private val ids: IdGenerator,
    private val languages: AppLanguagePort,
    private val savedState: SavedStateHandle,
    private val deckStore: MissionDeckStore = MemoryMissionDeckStore(),
    private val credits: CreditsPort,
    private val ads: AdRewardPort,
) : ViewModel() {
    val scan = com.koreansignswipe.ui.credits.ScanCredits(credits,ads,access,clock,viewModelScope)
    private val state = MutableStateFlow(MissionUiState())
    val uiState = state.asStateFlow()
    private var operation: Job? = null
    private var countdown: Job? = null
    private var generation = 0
    private var epoch = 0L
    private var attemptId: String? = savedState["attempt"]
    private var pending: MissionAttempt? = null
    private var deck: MissionDeck? = null
    private val deckPolicy = com.koreansignswipe.domain.policy.MissionDeckPolicy()

    init {
        viewModelScope.launch {
            photos.prune()
            epoch = store.generation()
            val previousEpoch = savedState.get<Long>("epoch")
            if (previousEpoch != null && previousEpoch != epoch) {
                clearSaved()
                access.clear()
            }
            state.update { it.copy(accessReady = access.read().isNotBlank(), accessBundled = access.bundled) }
            scan.refresh()
            viewModelScope.launch {
                store.observeGeneration().collect { current ->
                    if (current != epoch) {
                        epoch = current
                        leave()
                        deck = null
                        state.update { it.copy(selected=null) }
                        scan.clear()
                        access.clear()
                        state.update { it.copy(accessReady = access.read().isNotBlank()) }
            scan.clear()
                    }
                }
            }
            var restored = false
            languages.learnerLocales().collect { locale ->
                val missions = catalog.read(locale.tag)
                val ids = missions.map { it.id }
                val version = missions.firstOrNull()?.version ?: "missions-v1"
                deck = deckPolicy.restore(deck ?: deckStore.read(), ids, version, clock.nowMs())
                val legacy = savedState.get<String>("mission")
                if (!restored && legacy != null && legacy in ids) deck = deckPolicy.pick(deck, ids, version, legacy, clock.nowMs())
                deckStore.write(requireNotNull(deck))
                val selectedId = deck?.currentMissionId
                state.update {
                    it.copy(
                        missions = missions,
                        selected = missions.firstOrNull { m -> m.id == selectedId },
                    )
                }
                if (!restored) {
                    restored = true
                    restore()
                }
            }
        }
    }

    private suspend fun restore() {
        val mission = state.value.selected ?: return
        val key = savedState.get<String>("photo")
        val fields = savedState.get<ArrayList<String>>("result")
        if (fields != null) {
            try {
                val evaluation =
                    MissionEvaluation(
                        fields[0],
                        mission.id,
                        MissionVerdict.valueOf(fields[1]),
                        MissionReason.valueOf(fields[2]),
                        fields[3],
                        fields[4],
                    )
                pending =
                    MissionAttempt(
                        evaluation,
                        mission.version,
                        fields[5].toLong(),
                        LocalDateKey(fields[6]),
                    )
                state.update {
                    it.copy(
                        stage = MissionStage.RESULT,
                        photoKey = key,
                        result = evaluation,
                        saved = savedState["committed"] ?: false,
                        error =
                            if (
                                evaluation.verdict != MissionVerdict.INSUFFICIENT &&
                                    savedState.get<Boolean>("committed") != true
                            )
                                MissionEvaluationResult.Error(MissionError.SAVE_FAILED)
                            else null,
                    )
                }
            } catch (_: IllegalArgumentException) {
                clearSaved()
            }
        } else if (key != null) {
            try {
                val bytes =
                    if (savedState.get<Boolean>("normalized") == true) photos.read(key)
                    else photos.normalize(key)
                savedState["normalized"] = true
                state.update {
                    it.copy(stage = MissionStage.PREVIEW, photoKey = key, preview = bytes)
                }
                savedState.get<ArrayList<String>>("failure")?.let { failure ->
                    val error =
                        MissionEvaluationResult.Error(
                            MissionError.valueOf(failure[0]),
                            failure[1].toBoolean(),
                        )
                    val remaining =
                        ((failure[2].toLong() - clock.nowMs() + 999) / 1000)
                            .coerceIn(0, 86400)
                            .toInt()
                    state.update { it.copy(error = error, retrySeconds = remaining) }
                    startCountdown()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state.update {
                    it.copy(
                        stage = MissionStage.CAPTURE,
                        photoKey = key,
                        error = MissionEvaluationResult.Error(MissionError.INVALID_PHOTO),
                    )
                }
            }
        } else state.update { it.copy(stage = MissionStage.CAPTURE) }
    }

    fun select(id: String) = changeMission(id)

    fun drawMission() = changeMission(null)

    private fun changeMission(id: String?) {
        if (state.value.busy) return
        val missions=state.value.missions
        if(missions.isEmpty() || (id != null && missions.none { it.id == id })) return
        leave()
        state.update { it.copy(busy=true) }
        operation=viewModelScope.launch {
            try {
                val ids=missions.map { it.id }; val version=missions.first().version
                val next=if(id==null) deckPolicy.draw(deck,ids,version,clock.nowMs()) else deckPolicy.pick(deck,ids,version,id,clock.nowMs())
                deckStore.write(next);deck=next
                state.update { it.copy(selected=missions.firstOrNull { m->m.id==next.currentMissionId }, stage=MissionStage.CAPTURE,busy=false) }
                savedState["mission"]=next.currentMissionId
                savedState["epoch"]=epoch
            } catch(e:CancellationException){throw e} catch(_:Exception){ showError(MissionError.SAVE_FAILED) }
        }
    }

    fun takePhoto() {
        if (state.value.busy || state.value.selected == null) return
        val mine = ++generation
        state.update {
            it.copy(busy = true, error = null, result = null, saved = false, preview = null)
        }
        operation =
            viewModelScope.launch {
                state.value.photoKey?.let { photos.delete(it) }
                try {
                    val key = photos.create()
                    if (mine != generation) {
                        photos.delete(key)
                        return@launch
                    }
                    savedState["submitted"]=false
                    attemptId = ids.next()
                    pending = null
                    savedState.remove<ArrayList<String>>("result")
                    savedState.remove<Boolean>("committed")
                    savedState.remove<ArrayList<String>>("failure")
                    savedState["normalized"] = false
                    savedState["photo"] = key
                    savedState["attempt"] = attemptId
                    savedState["epoch"] = epoch
                    state.update {
                        it.copy(
                            photoKey = key,
                            stage = MissionStage.CAPTURE,
                            busy = false,
                            launchCamera = true,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    showError(MissionError.INVALID_PHOTO)
                }
            }
    }

    fun cameraLaunched() {
        state.update { it.copy(launchCamera = false) }
    }

    fun cameraResult(ok: Boolean) {
        val key = state.value.photoKey ?: return
        if (!ok) {
            operation = viewModelScope.launch { photos.delete(key) }
            savedState.remove<String>("photo")
            state.update {
                it.copy(photoKey = null, preview = null, busy = false, launchCamera = false)
            }
            return
        }
        val mine = generation
        state.update { it.copy(busy = true, launchCamera = false) }
        operation =
            viewModelScope.launch {
                try {
                    val bytes = photos.normalize(key)
                    if (mine == generation) {
                        savedState["normalized"] = true
                        state.update {
                            it.copy(
                                stage = MissionStage.PREVIEW,
                                preview = bytes,
                                busy = false,
                                error = null,
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (mine == generation) showError(MissionError.INVALID_PHOTO)
                }
            }
    }

    fun cameraUnavailable() {
        cameraResult(false)
        showError(MissionError.CAMERA_UNAVAILABLE)
    }

    fun submit() {
        val s = state.value
        if (s.busy || s.stage != MissionStage.PREVIEW || s.preview == null || s.retrySeconds > 0)
            return
        if (!s.accessReady) {
            showError(MissionError.ACCESS_REQUIRED)
            return
        }
        if (!s.consent) state.update { it.copy(askConsent = true) } else send()
    }

    fun consent(allow: Boolean) {
        state.update { it.copy(askConsent = false, consent = allow) }
        if (allow) submit()
    }

    private fun send() {
        val s = state.value
        val mission = s.selected ?: return
        val id = attemptId ?: return
        val photo = s.preview ?: return
        val mine = generation
        val requestedEpoch = epoch
        state.update { it.copy(stage = MissionStage.UPLOADING, busy = true, error = null) }
        savedState.remove<ArrayList<String>>("failure")
        operation =
            viewModelScope.launch {
                try {
                    val token = access.read()
                    if(token.isBlank()) { showError(MissionError.ACCESS_REQUIRED);return@launch }
                    if(!scan.allow(recovery=savedState.get<Boolean>("submitted")==true)) {
                        state.update { it.copy(busy=false,stage=MissionStage.PREVIEW) }
                        if(!scan.state.value.exhausted) state.update { it.copy(error=MissionEvaluationResult.Error(MissionError.OFFLINE,true)) }
                        return@launch
                    }
                    savedState["submitted"]=true
                    val response = judge.evaluate(mission.id, mission.version, id, photo, token)
                    if (mine != generation) return@launch
                    if(response is MissionEvaluationResult.Error && response.code==MissionError.CREDITS_EXHAUSTED) {savedState["submitted"]=false;scan.received(response.balance)} else viewModelScope.launch { scan.refresh() }
                    state.update { it.copy(notCharged=(response is MissionEvaluationResult.Error && response.code !in setOf(MissionError.OFFLINE,MissionError.TIMEOUT,MissionError.SERVICE_UNAVAILABLE,MissionError.UNRECOVERABLE,MissionError.INVALID_RESPONSE,MissionError.SAVE_FAILED)) || (response is MissionEvaluationResult.Success && response.evaluation.verdict==MissionVerdict.INSUFFICIENT)) }
                    when (response) {
                        is MissionEvaluationResult.Success -> {
                            val now = clock.nowMs()
                            val attempt =
                                MissionAttempt(
                                    response.evaluation,
                                    mission.version,
                                    now,
                                    dates.dateOf(now),
                                )
                            pending = attempt
                            savedState["result"] =
                                arrayListOf(
                                    id,
                                    attempt.evaluation.verdict.name,
                                    attempt.evaluation.reason.name,
                                    attempt.evaluation.policyVersion,
                                    attempt.evaluation.modelVersion,
                                    now.toString(),
                                    attempt.localDate.value,
                                )
                            state.update {
                                it.copy(
                                    stage = MissionStage.RESULT,
                                    result = response.evaluation,
                                    busy = false,
                                )
                            }
                            if (response.evaluation.verdict != MissionVerdict.INSUFFICIENT)
                                save(attempt, requestedEpoch, mine)
                        }
                        is MissionEvaluationResult.Error -> {
                            savedState["failure"] =
                                arrayListOf(
                                    response.code.name,
                                    response.retryable.toString(),
                                    (clock.nowMs() + response.retryAfterSeconds * 1000L).toString(),
                                )
                            state.update {
                                it.copy(
                                    stage = MissionStage.PREVIEW,
                                    busy = false,
                                    error = response,
                                    retrySeconds = response.retryAfterSeconds,
                                )
                            }
                            startCountdown()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (mine == generation) showError(MissionError.SERVICE_UNAVAILABLE)
                }
            }
    }

    private suspend fun save(attempt: MissionAttempt, expectedEpoch: Long, mine: Int) {
        state.update { it.copy(busy = true) }
        val result =
            try {
                store.commitOnce(attempt, expectedEpoch)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                MissionCommit.FAILED
            }
        if (mine != generation) return
        if (result == MissionCommit.STALE) {
            leave()
            return
        }
        val ok = result == MissionCommit.SAVED || result == MissionCommit.ALREADY_SAVED
        savedState["committed"] = ok
        state.update {
            it.copy(
                busy = false,
                saved = ok,
                error = if (ok) null else MissionEvaluationResult.Error(MissionError.SAVE_FAILED),
            )
        }
    }

    fun retrySave() {
        val attempt = pending ?: return
        if (state.value.busy || state.value.saved) return
        val mine = generation
        val requestedEpoch = epoch
        operation = viewModelScope.launch { save(attempt, requestedEpoch, mine) }
    }

    fun retry() {
        if (state.value.error?.retryable == true) submit()
    }

    fun newAttempt() {
        if (state.value.busy || state.value.retrySeconds > 0) return
        savedState["submitted"]=false
        attemptId = ids.next()
        savedState["attempt"] = attemptId
        savedState.remove<ArrayList<String>>("failure")
        state.update { it.copy(error = null) }
        submit()
    }

    fun requestLeave() {
        state.update { it.copy(confirmLeave = true) }
    }

    fun cancelLeave() {
        state.update { it.copy(confirmLeave = false) }
    }

    fun leave() {
        generation++
        operation?.cancel()
        countdown?.cancel()
        val key = state.value.photoKey
        if (key != null) viewModelScope.launch { photos.delete(key) }
        pending = null
        attemptId = null
        clearSaved()
        state.update { MissionUiState(missions = it.missions, selected=it.selected, accessReady = it.accessReady, accessBundled = it.accessBundled) }
    }

    private fun startCountdown() {
        countdown?.cancel()
        countdown =
            viewModelScope.launch {
                while (state.value.retrySeconds > 0) {
                    delay(1000)
                    state.update { it.copy(retrySeconds = (it.retrySeconds - 1).coerceAtLeast(0)) }
                }
            }
    }

    private fun clearSaved() {
        listOf(
                "submitted",
                "mission",
                "photo",
                "attempt",
                "result",
                "committed",
                "epoch",
                "normalized",
                "failure",
            )
            .forEach { savedState.remove<Any>(it) }
    }

    fun saveAccess(token: String) {
        viewModelScope.launch {
            try {
                access.write(token.trim())
                state.update { it.copy(accessReady = token.isNotBlank(), error = null) }
                scan.clear();scan.refresh()
            } catch (_: Exception) {
                showError(MissionError.ACCESS_REQUIRED)
            }
        }
    }

    fun resumeAfterReward() {
        state.update { it.copy(error=null) }
        submit()
    }

    fun clearAccess() {
        viewModelScope.launch {
            access.clear()
            state.update { it.copy(accessReady = false) }
            scan.clear()
        }
    }

    private fun showError(code: MissionError) {
        state.update {
            it.copy(
                busy = false,
                launchCamera = false,
                error = MissionEvaluationResult.Error(code),
                stage = if (it.preview == null) MissionStage.CAPTURE else MissionStage.PREVIEW,
            )
        }
    }
}
