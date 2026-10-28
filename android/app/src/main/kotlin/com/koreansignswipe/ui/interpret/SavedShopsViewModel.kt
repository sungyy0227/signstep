package com.koreansignswipe.ui.interpret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.ShopHistoryPort
import com.koreansignswipe.domain.port.ShopTaxonomyPort
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.learnerLocales
import com.koreansignswipe.ui.navigation.AppCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One saved shop with its words in the app language; [label] is null when this build cannot show its IDs. */
data class SavedShopRow(val requestId: String, val savedAtMs: Long, val level: DescriptionLevel?, val label: ShopLabel?, val categoryId: String? = null)

data class SavedShopsUiState(val loading: Boolean = true, val rows: List<SavedShopRow> = emptyList())

/**
 * FR-42 saved shops, newest first. The words are looked up again whenever the app language changes, from the
 * same bundle as the live result, so a saved shop reads exactly like it did and never needs another call.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SavedShopsViewModel @Inject constructor(
    private val history: ShopHistoryPort,
    private val taxonomy: ShopTaxonomyPort,
    languages: AppLanguagePort,
    private val app: AppCoordinator,
) : ViewModel() {
    val uiState: StateFlow<SavedShopsUiState> =
        combine(history.observe(), languages.learnerLocales()) { shops, locale -> shops to locale.tag }
            .mapLatest { (shops, locale) ->
                val version = taxonomy.version()
                SavedShopsUiState(loading = false, rows = shops.map { row(it, locale, version) })
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SavedShopsUiState())

    private suspend fun row(shop: SavedShop, locale: String, version: String?): SavedShopRow {
        val i = shop.interpretation
        val label =
            if (i.taxonomyVersion != version || i.categoryId == null || i.descriptionId == null) null
            else (taxonomy.label(locale, i.categoryId!!, i.descriptionId!!) as? ShopLabelResult.Found)?.label
        return SavedShopRow(i.requestId, shop.savedAtMs, i.level, label, i.categoryId)
    }

    suspend fun photo(requestId: String): ByteArray? = history.photo(requestId)

    fun open(requestId: String) = app.openShop(requestId)

    fun explainShop() = app.openInterpret()

    fun delete(requestId: String) {
        viewModelScope.launch { history.delete(requestId) }
    }
}
