package com.koreansignswipe.ui.interpret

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

enum class InterpretStage {
    CAPTURE,
    PREVIEW,
    UPLOADING,
    RESULT,
}

data class InterpretUiState(
    val stage: InterpretStage = InterpretStage.CAPTURE,
    val photoKey: String? = null,
    val preview: ByteArray? = null,
    val launchCamera: Boolean = false,
    val busy: Boolean = false,
    val consent: Boolean = false,
    val askConsent: Boolean = false,
    val accessReady: Boolean = false,
    val error: InterpretResult.Error? = null,
    val result: ShopInterpretation? = null,
    /** Bundled words for an IDENTIFIED result in the current app language. */
    val label: ShopLabel? = null,
    /** Shown with UNSUPPORTED: what the interpreter does cover. */
    val categories: List<String> = emptyList(),
    val retrySeconds: Int = 0,
    val confirmLeave: Boolean = false,
    val notCharged: Boolean = false,
    /** FR-42: the shown result and its photo are in My words › Shops. */
    val savedToHistory: Boolean = false,
)

/**
 * SC-18 sign interpreter (FR-37..41). One request ID per photo: retries and recreation reuse it, so the
 * server's receipt answers instead of a second paid call. Nothing calls the server by itself. A result that is
 * shown is kept in [history] with its photo (FR-42), once per request ID.
 */
@dagger.hilt.android.lifecycle.HiltViewModel
class InterpretViewModel
@javax.inject.Inject
constructor(
    private val interpreter: SignInterpreterPort,
    private val taxonomy: ShopTaxonomyPort,
    private val photos: MissionPhotoPort,
    private val access: MissionAccessPort,
    private val ids: IdGenerator,
    private val languages: AppLanguagePort,
    private val savedState: SavedStateHandle,
    private val history: ShopHistoryPort,
    private val clock: EpochClock,
    private val credits: CreditsPort,
    private val ads: AdRewardPort,
) : ViewModel() {
    val scan = com.koreansignswipe.ui.credits.ScanCredits(credits,ads,access,clock,viewModelScope)
    private val state = MutableStateFlow(InterpretUiState())
    val uiState = state.asStateFlow()
    private var operation: Job? = null
    private var countdown: Job? = null
    private var generation = 0
    private var requestId: String? = savedState["request"]
    private var locale = languages.current().shown

    init {
        viewModelScope.launch {
            photos.prune()
            state.update { it.copy(accessReady = access.read().isNotBlank()) }
            scan.refresh()
            restore()
            languages.learnerLocales().collect { current ->
                locale = current.tag
                relabel()
            }
        }
    }

    private suspend fun restore() {
        val key = savedState.get<String>("photo")
        val fields = savedState.get<ArrayList<String>>("result")
        if (key == null) return
        try {
            val bytes = if (savedState.get<Boolean>("normalized") == true) photos.read(key) else photos.normalize(key)
            savedState["normalized"] = true
            val result = fields?.let { restoredResult(it) }
            state.update {
                it.copy(
                    stage = if (result != null) InterpretStage.RESULT else InterpretStage.PREVIEW,
                    photoKey = key,
                    preview = bytes,
                    result = result,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            clearSaved()
            state.update { it.copy(error = InterpretResult.Error(MissionError.INVALID_PHOTO)) }
        }
    }

    private fun restoredResult(fields: ArrayList<String>): ShopInterpretation? =
        runCatching {
                ShopInterpretation(
                    fields[0],
                    InterpretStatus.valueOf(fields[1]),
                    fields[2].ifEmpty { null },
                    fields[3].ifEmpty { null },
                    fields[4].ifEmpty { null }?.let(DescriptionLevel::valueOf),
                    fields[5],
                    fields[6],
                )
            }
            .getOrNull()

    /** Looks up the words for the current result in the app language; an unknown ID is an error, never shown. */
    private suspend fun relabel() {
        val result = state.value.result ?: return
        state.update { it.copy(categories = taxonomy.categoryNames(locale)) }
        if (result.status != InterpretStatus.IDENTIFIED) return
        when (val found = taxonomy.label(locale, result.categoryId!!, result.descriptionId!!)) {
            is ShopLabelResult.Found -> {
                state.update { it.copy(label = found.label) }
                keep(result)
            }
            ShopLabelResult.Unknown -> {
                savedState.remove<ArrayList<String>>("result")
                state.update {
                    it.copy(
                        stage = InterpretStage.PREVIEW,
                        result = null,
                        label = null,
                        error = InterpretResult.Error(MissionError.INVALID_RESPONSE),
                    )
                }
            }
        }
    }

    /** Saves a shown result once; a restored result asks again, which the store answers without a second copy. */
    private suspend fun keep(result: ShopInterpretation) {
        if (state.value.savedToHistory) return
        val photo = state.value.preview ?: return
        val kept = history.save(result, photo, clock.nowMs())
        if (kept && state.value.result?.requestId == result.requestId) state.update { it.copy(savedToHistory = true) }
    }

    fun takePhoto() {
        if (state.value.busy) return
        val mine = ++generation
        countdown?.cancel()
        state.update { it.copy(busy = true, error = null, result = null, label = null, preview = null, retrySeconds = 0, savedToHistory = false) }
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
                    requestId = ids.next()
                    savedState.remove<ArrayList<String>>("result")
                    savedState["normalized"] = false
                    savedState["photo"] = key
                    savedState["request"] = requestId
                    state.update {
                        it.copy(photoKey = key, stage = InterpretStage.CAPTURE, busy = false, launchCamera = true)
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
            clearSaved()
            state.update { it.copy(photoKey = null, preview = null, busy = false, launchCamera = false) }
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
                            it.copy(stage = InterpretStage.PREVIEW, preview = bytes, busy = false, error = null)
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
        if (s.busy || s.stage != InterpretStage.PREVIEW || s.preview == null || s.retrySeconds > 0) return
        if (s.error != null && !s.error.retryable) return
        if (!s.consent) state.update { it.copy(askConsent = true) } else send()
    }

    fun consent(allow: Boolean) {
        state.update { it.copy(askConsent = false, consent = allow) }
        if (allow) submit()
    }

    private fun send() {
        val photo = state.value.preview ?: return
        val id = requestId ?: return
        val mine = generation
        state.update { it.copy(stage = InterpretStage.UPLOADING, busy = true, error = null) }
        operation =
            viewModelScope.launch {
                try {
                    val token = access.read()
                    if(token.isBlank()) { showError(MissionError.ACCESS_REQUIRED);return@launch }
                    if(!scan.allow(recovery=savedState.get<Boolean>("submitted")==true)) {
                        state.update { it.copy(busy=false,stage=InterpretStage.PREVIEW) }
                        if(!scan.state.value.exhausted) showError(MissionError.OFFLINE,true)
                        return@launch
                    }
                    val version = taxonomy.version()
                    when {
                        token.isBlank() -> showError(MissionError.ACCESS_REQUIRED)
                        version == null -> showError(MissionError.VERSION_MISMATCH)
                        else -> { savedState["submitted"]=true;handle(interpreter.interpret(id, version, photo, token), mine) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (mine == generation) showError(MissionError.SERVICE_UNAVAILABLE, retryable = true)
                }
            }
    }

    private suspend fun handle(response: InterpretResult, mine: Int) {
        if (mine != generation) return
        if(response is InterpretResult.Error && response.code==MissionError.CREDITS_EXHAUSTED) {savedState["submitted"]=false;scan.received(response.balance)} else viewModelScope.launch { scan.refresh() }
        state.update { it.copy(notCharged=(response is InterpretResult.Error && response.code !in setOf(MissionError.OFFLINE,MissionError.TIMEOUT,MissionError.SERVICE_UNAVAILABLE,MissionError.UNRECOVERABLE,MissionError.INVALID_RESPONSE,MissionError.SAVE_FAILED)) || (response is InterpretResult.Success && response.interpretation.status!=InterpretStatus.IDENTIFIED)) }
        when (response) {
            is InterpretResult.Success -> {
                val r = response.interpretation
                savedState["result"] =
                    arrayListOf(
                        r.requestId,
                        r.status.name,
                        r.categoryId.orEmpty(),
                        r.descriptionId.orEmpty(),
                        r.level?.name.orEmpty(),
                        r.taxonomyVersion,
                        r.modelVersion,
                    )
                state.update { it.copy(stage = InterpretStage.RESULT, result = r, label = null, busy = false, savedToHistory = false) }
                relabel()
            }
            is InterpretResult.Error -> {
                state.update {
                    it.copy(
                        stage = InterpretStage.PREVIEW,
                        busy = false,
                        error = response,
                        retrySeconds = response.retryAfterSeconds,
                    )
                }
                startCountdown()
            }
        }
    }

    /** Only a retryable error is retried, with the same request ID; a result is never sent again. */
    fun retry() {
        val error = state.value.error ?: return
        if (error.retryable && state.value.stage == InterpretStage.PREVIEW) {
            state.update { it.copy(error = null) }
            submit()
        }
    }

    fun requestLeave() {
        state.update { it.copy(confirmLeave = true) }
    }

    fun cancelLeave() {
        state.update { it.copy(confirmLeave = false) }
    }

    /** Back to the start: a late answer is ignored and the temporary photo is deleted. */
    fun leave() {
        generation++
        operation?.cancel()
        countdown?.cancel()
        state.value.photoKey?.let { key -> viewModelScope.launch { photos.delete(key) } }
        requestId = null
        clearSaved()
        state.update { InterpretUiState(accessReady = it.accessReady, consent = it.consent) }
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
        listOf("photo", "request", "result", "normalized", "submitted").forEach { savedState.remove<Any>(it) }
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

    private fun showError(code: MissionError, retryable: Boolean = false) {
        state.update {
            it.copy(
                busy = false,
                launchCamera = false,
                error = InterpretResult.Error(code, retryable),
                stage = if (it.preview == null) InterpretStage.CAPTURE else InterpretStage.PREVIEW,
            )
        }
    }
}
