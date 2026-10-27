package com.koreansignswipe.ui.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.MemoryStage
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.ui.format.DateTimeFormatter
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.learnerLocales
import com.koreansignswipe.ui.navigation.AppCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/** SC-07 About this scene: an AI-generated fictional storefront, the place that inspired it and what was changed. */
data class SceneInfo(val fictional: Boolean, val location: String?, val modification: String)

data class DetailUiState(
    val cardId: CardId,
    val categoryName: String,
    val photo: AssetId,
    val location: String?,
    val korean: String,
    val meaning: String?,
    val context: String?,
    val stage: MemoryStage,
    val level: Int,
    val known: Boolean,
    val correct: Int,
    val wrong: Int,
    val lastStudied: String,
    val nextReview: String,
    val readyToRevisit: Boolean,
    val source: SceneInfo,
    val audioAvailable: Boolean = false,
    val isFallback: Boolean = false,
)

/**
 * SC-07, read-only: the word, its memory level and counts, the last and next dates in the device's
 * time zone, and where the scene comes from. A card without a record has no detail (null).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DetailViewModel(
    store: LearningStore,
    private val catalog: CatalogPort,
    private val clock: EpochClock,
    private val app: AppCoordinator,
    private val zone: ZoneId,
    private val languages: AppLanguagePort,
    private val preferences: PreferencesStore? = null,
) : ViewModel() {
    @Inject constructor(store: LearningStore, catalog: CatalogPort, clock: EpochClock, app: AppCoordinator, preferences: PreferencesStore,
                        languages: AppLanguagePort) :
        this(store, catalog, clock, app, ZoneId.systemDefault(), languages, preferences)

    private val opened = MutableStateFlow<CardId?>(null)

    val uiState: StateFlow<DetailUiState?> = opened.flatMapLatest { id ->
        if (id == null) flowOf(null) else combine(store.observe(), languages.learnerLocales()) { read, locale -> build(id, read, locale) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun open(cardId: CardId) {
        opened.value = cardId
    }

    fun back() = app.backFromDetail()

    private suspend fun build(id: CardId, read: ReadLearningResult, learner: LearnerLocale): DetailUiState? {
        val record = (read as? ReadLearningResult.Loaded)?.learning?.state?.records?.get(id) ?: return null
        val catalog = (catalog.readCards() as? CatalogResult.Loaded)?.catalog ?: return null
        val card = catalog.cards.firstOrNull { it.id == id } ?: return null
        val locale = Locale.forLanguageTag(learner.tag)
        val labels = (this.catalog.readLabels(learner) as? LabelsResult.Found)?.labels
        val explanation = (this.catalog.readExplanation(id, learner) as? ExplanationResult.Found)?.explanation
        val location = labels?.locations?.get(card.locationId)
        val scene = catalog.scenes[card.photoAssetId]
        val voice = (preferences?.observe()?.firstOrNull() as? PreferencesResult.Loaded)?.preferences?.selectedVoiceId ?: VoiceId.DEFAULT
        return DetailUiState(
            cardId = id,
            categoryName = labels?.categories?.get(card.categoryId)?.name ?: card.categoryId.value,
            photo = card.photoAssetId,
            location = location,
            korean = card.koreanText,
            meaning = explanation?.meaning,
            context = explanation?.context,
            isFallback = explanation != null && explanation.languageTag.language != learner.language,
            stage = record.stage,
            level = record.level,
            known = record.isKnown,
            correct = record.correctCount,
            wrong = record.wrongCount,
            lastStudied = DateTimeFormatter.format(record.lastStudiedAtMs, locale, zone),
            nextReview = DateTimeFormatter.format(record.nextReviewAtMs, locale, zone),
            readyToRevisit = record.isDueAt(clock.nowMs()),
            source = SceneInfo(scene?.fictional ?: true, location, scene?.modification.orEmpty()),
            audioAvailable = this.catalog.availableAudio(voice, id) is AudioAvailability.Available,
        )
    }
}
