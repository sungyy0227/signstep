package com.koreansignswipe.ui.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.platform.locale.learnerLocales
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.MemoryStage
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.ui.navigation.AppCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** SC-06 filter tabs: All, To review (levels 1–2), Known (3–5). */
enum class RecordFilter { ALL, REVIEW, KNOWN }

/** FR-56: My words holds the official Learning Words and the learner's own Saved Signs, kept apart. */
enum class RecordsSection { WORDS, SIGNS }

/** Why the list is empty: nothing studied yet (Start learning) or only this filter (Show all). */
enum class RecordsEmpty { NOTHING_YET, FILTER }

/** `dueText`: due now, in hours below a day (rounded up), then in days. */
sealed interface DueLabel {
    data object Now : DueLabel
    data class Hours(val hours: Int) : DueLabel
    data class Days(val days: Int) : DueLabel

    companion object {
        private const val HOUR = 3_600_000L
        private const val DAY = 86_400_000L

        fun of(record: LearningRecord, nowMs: Long): DueLabel {
            val ms = record.nextReviewAtMs - nowMs
            return when {
                ms <= 0 -> Now
                ms < DAY -> Hours(ceil(ms.toDouble() / HOUR).toInt())
                else -> Days((ms.toDouble() / DAY).roundToInt())
            }
        }
    }
}

/** One `.word-card`: stage chip, Korean, level dots, category · due. Deliberately no meaning. */
data class RecordRow(
    val cardId: CardId,
    val korean: String,
    val stage: MemoryStage,
    val level: Int,
    val known: Boolean,
    val categoryName: String,
    val due: DueLabel,
)

data class RecordCounts(val all: Int = 0, val toReview: Int = 0, val known: Int = 0)

data class RecordsUiState(
    val loading: Boolean = true,
    val readFailure: Boolean = false,
    val filter: RecordFilter = RecordFilter.ALL,
    val counts: RecordCounts = RecordCounts(),
    val rows: List<RecordRow> = emptyList(),
    val empty: RecordsEmpty? = null,
    /** First visible row and its offset, kept while a detail is open (`detailBackRestoresFilterAndScroll`). */
    val scroll: Pair<Int, Int> = 0 to 0,
    val section: RecordsSection = RecordsSection.WORDS,
)

/**
 * SC-06 My words, a read-only view of the saved records (QUIZ-11): newest choice first, the same time
 * by id. The filter and the scroll position live here, in the Activity-scoped ViewModel, so a trip to
 * a detail comes back to the same place. Nothing here ever writes (AC-10).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RecordsViewModel @Inject constructor(
    store: LearningStore,
    catalog: CatalogPort,
    private val clock: EpochClock,
    private val app: AppCoordinator,
    languages: AppLanguagePort,
) : ViewModel() {
    private data class Local(
        val filter: RecordFilter = RecordFilter.ALL,
        val scroll: Pair<Int, Int> = 0 to 0,
        val section: RecordsSection = RecordsSection.WORDS,
    )

    private val local = MutableStateFlow(Local())
    private val content = languages.learnerLocales().mapLatest { locale ->
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards.orEmpty()
        cards to (catalog.readLabels(locale) as? LabelsResult.Found)?.labels
    }

    val uiState: StateFlow<RecordsUiState> = combine(store.observe(), content, local) { read, (cards, labels), local ->
        val records = (read as? ReadLearningResult.Loaded)?.learning?.state?.records
            ?: return@combine RecordsUiState(loading = false, readFailure = true, filter = local.filter, section = local.section)
        val now = clock.nowMs()
        val studied = cards.filter { it.id in records }
        val shown = studied.filter { card ->
            val record = records.getValue(card.id)
            when (local.filter) {
                RecordFilter.ALL -> true
                RecordFilter.REVIEW -> record.isReview
                RecordFilter.KNOWN -> record.isKnown
            }
        }.sortedWith(compareByDescending<com.koreansignswipe.domain.model.Card> { records.getValue(it.id).lastStudiedAtMs }.thenBy { it.id.value })
        RecordsUiState(
            loading = false,
            filter = local.filter,
            counts = RecordCounts(studied.size, studied.count { records.getValue(it.id).isReview }, studied.count { records.getValue(it.id).isKnown }),
            rows = shown.map { card ->
                val record = records.getValue(card.id)
                RecordRow(card.id, card.koreanText, record.stage, record.level, record.isKnown,
                    labels?.categories?.get(card.categoryId)?.name ?: card.categoryId.value, DueLabel.of(record, now))
            },
            empty = when {
                studied.isEmpty() -> RecordsEmpty.NOTHING_YET
                shown.isEmpty() -> RecordsEmpty.FILTER
                else -> null
            },
            scroll = local.scroll,
            section = local.section,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RecordsUiState())

    fun setFilter(filter: RecordFilter) = local.update { if (it.filter == filter) it else Local(filter = filter, section = it.section) }

    /** The section stays while a saved sign or a word is open, so Back returns to it. */
    fun setSection(section: RecordsSection) = local.update { it.copy(section = section) }

    fun showAll() = setFilter(RecordFilter.ALL)

    fun saveScroll(index: Int, offset: Int) = local.update { it.copy(scroll = index to offset) }

    fun openDetail(cardId: CardId) = app.openDetail(cardId)

    fun startLearning() = app.goHome()
}
