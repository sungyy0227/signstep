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

/** FR-54: whether a READ result is on this device. FAILED offers another try that never calls the interpreter. */
enum class SaveState {
    NONE,
    SAVED,
    FAILED,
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
    /** The build carries its token: no access setup is shown. */
    val accessBundled: Boolean = false,
    val error: InterpretResult.Error? = null,
    val result: SignInterpretation? = null,
    /** The app language's interpreter tag, to say when a result was written in another language (FR-57). */
    val appLanguage: String = "en",
    val retrySeconds: Int = 0,
    val confirmLeave: Boolean = false,
    val notCharged: Boolean = false,
    val saved: SaveState = SaveState.NONE,
)

/**
 * SC-18 sign meaning interpreter (FR-52~57). One request ID per photo, sent in one language: retries and recreation
 * reuse both, so the server's receipt answers instead of a second paid call. Nothing calls the server by itself.
 * A READ result is kept in [signs] with its photo once per request ID; when that fails, [retrySave] tries again
 * from the result in memory, never from the interpreter. The words are shown as written, whatever the app language.
 */
@dagger.hilt.android.lifecycle.HiltViewModel
class InterpretViewModel
@javax.inject.Inject
constructor(
    private val interpreter: SignInterpreterPort,
    private val photos: MissionPhotoPort,
    private val access: MissionAccessPort,
    private val ids: IdGenerator,
    private val languages: AppLanguagePort,
    private val savedState: SavedStateHandle,
    private val signs: SavedSignsPort,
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
    private var locale = LearnerLocale(languages.current().shown)

    init {
        viewModelScope.launch {
            photos.prune()
            state.update { it.copy(accessReady = access.read().isNotBlank(), accessBundled = access.bundled) }
            scan.refresh()
            restore()
            languages.learnerLocales().collect { current ->
                locale = current
                state.update { it.copy(appLanguage = SignInterpreterContract.languageFor(current)) }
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
            // A result restored after the process died is saved now; the store keeps one copy per request ID.
            result?.let { keep(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            clearSaved()
            state.update { it.copy(error = InterpretResult.Error(MissionError.INVALID_PHOTO)) }
        }
    }

    /** The result as SavedState strings: eight fields, then three per term. */
    private fun fields(r: SignInterpretation): ArrayList<String> =
        arrayListOf(r.requestId, r.status.name, r.koreanText, r.meaning, r.context, r.language, r.interpretVersion, r.modelVersion)
            .apply { r.terms.forEach { addAll(listOf(it.korean, it.explanation, it.isName.toString())) } }

    private fun restoredResult(fields: ArrayList<String>): SignInterpretation? =
        runCatching {
                require(fields.size >= 8 && (fields.size - 8) % 3 == 0)
                SignInterpretation(
                    fields[0], SignReadStatus.valueOf(fields[1]), fields[2], fields[3],
                    fields.drop(8).chunked(3).map { SignTerm(it[0], it[1], it[2].toBooleanStrict()) },
                    fields[4], fields[5], fields[6], fields[7],
                )
            }
            .getOrNull()

    /** Saves a READ result once; saving again for the same request ID is answered by the store without a copy. */
    private suspend fun keep(result: SignInterpretation) {
        if (result.status != SignReadStatus.READ || state.value.saved == SaveState.SAVED) return
        val photo = state.value.preview ?: return
        val kept = signs.save(result, photo, clock.nowMs())
        if (state.value.result?.requestId == result.requestId)
            state.update { it.copy(saved = if (kept) SaveState.SAVED else SaveState.FAILED) }
    }

    /** FR-54: after a failed save, the same result is saved again. No interpreter call, no scan. */
    fun retrySave() {
        val result = state.value.result ?: return
        if (state.value.saved != SaveState.FAILED || state.value.busy) return
        viewModelScope.launch { keep(result) }
    }

    fun takePhoto() {
        if (state.value.busy) return
        val mine = ++generation
        countdown?.cancel()
        state.update { it.copy(busy = true, error = null, result = null, preview = null, retrySeconds = 0, saved = SaveState.NONE) }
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
                    savedState.remove<String>("language")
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
                    // The first send fixes the language for this request ID, so a retry is the same request (FR-57).
                    val language = savedState.get<String>("language") ?: SignInterpreterContract.languageFor(locale)
                    savedState["language"] = language
                    savedState["submitted"] = true
                    handle(interpreter.interpret(id, language, photo, token), mine)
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
        state.update { it.copy(notCharged=(response is InterpretResult.Error && response.code !in setOf(MissionError.OFFLINE,MissionError.TIMEOUT,MissionError.SERVICE_UNAVAILABLE,MissionError.UNRECOVERABLE,MissionError.INVALID_RESPONSE,MissionError.SAVE_FAILED)) || (response is InterpretResult.Success && response.interpretation.status!=SignReadStatus.READ)) }
        when (response) {
            is InterpretResult.Success -> {
                val r = response.interpretation
                savedState["result"] = fields(r)
                state.update { it.copy(stage = InterpretStage.RESULT, result = r, busy = false, saved = SaveState.NONE) }
                keep(r)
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
        state.update { InterpretUiState(accessReady = it.accessReady, accessBundled = it.accessBundled, consent = it.consent, appLanguage = it.appLanguage) }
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
        listOf("photo", "request", "result", "normalized", "submitted", "language").forEach { savedState.remove<Any>(it) }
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
