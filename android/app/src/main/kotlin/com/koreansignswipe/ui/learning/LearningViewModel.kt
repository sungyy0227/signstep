package com.koreansignswipe.ui.learning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.ui.navigation.AppCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** Phase 4 entry into SC-04: the saved session's current photo only. Deck and choices are Phase 5. */
data class LearningUiState(
    val loading: Boolean = true,
    val categoryName: String? = null,
    val index: Int = 0,
    val total: Int = 0,
    val done: Int = 0,
    val photo: AssetId? = null,
    val location: String? = null,
)

@HiltViewModel
class LearningViewModel @Inject constructor(
    private val store: LearningStore,
    private val catalog: CatalogPort,
    private val app: AppCoordinator,
) : ViewModel() {
    private val content = flow {
        val cards = (catalog.readCards() as? CatalogResult.Loaded)?.catalog?.cards.orEmpty()
        val labels = (catalog.readLabels(LearnerLocale(Locale.getDefault().toLanguageTag())) as? LabelsResult.Found)?.labels
        emit(cards to labels)
    }

    /** The photo is the unconfirmed answer's card if there is one, otherwise the current card. */
    val uiState: StateFlow<LearningUiState> = combine(store.observe(), content) { read, (cards, labels) ->
        val session = (read as? ReadLearningResult.Loaded)?.learning?.state?.let { state -> state.session?.let { it to state.pendingAnswer } }
            ?: return@combine LearningUiState(loading = false)
        val (s, pending) = session
        val shownId = pending ?: s.currentCardId
        val card = cards.firstOrNull { it.id == shownId }
        val category = when (val origin = s.origin) {
            is SessionRequest.NewInCategory -> origin.categoryId
            is SessionRequest.Browse -> origin.categoryId
            is SessionRequest.Review -> null
        }
        LearningUiState(
            loading = false,
            categoryName = category?.let { labels?.categories?.get(it)?.name ?: it.value },
            index = if (pending != null) s.cursor else s.cursor + 1,
            total = s.cardIds.size,
            done = s.cursor,
            photo = card?.photoAssetId,
            location = card?.let { labels?.locations?.get(it.locationId) },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LearningUiState())

    fun close() = app.goHome()
}
