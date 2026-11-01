package com.koreansignswipe.ui.interpret

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.SavedSign
import com.koreansignswipe.domain.model.SignInterpreterContract
import com.koreansignswipe.domain.port.SavedSignsPort
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.learnerLocales
import com.koreansignswipe.ui.navigation.AppCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SavedSignsUiState(
    val loading: Boolean = true,
    val signs: List<SavedSign> = emptyList(),
    /** The app language's interpreter tag; a sign written in another language says so (FR-57). */
    val appLanguage: String = "en",
)

/**
 * FR-55/56 Saved Signs, newest first, read straight from this device. This view model has no interpreter and no
 * scan credits to call (IN-15): listing, opening and deleting a saved sign is free and works offline.
 */
@HiltViewModel
class SavedSignsViewModel @Inject constructor(
    private val signs: SavedSignsPort,
    languages: AppLanguagePort,
    private val app: AppCoordinator,
) : ViewModel() {
    val uiState: StateFlow<SavedSignsUiState> =
        combine(signs.observe(), languages.learnerLocales()) { saved, locale ->
                SavedSignsUiState(loading = false, signs = saved, appLanguage = SignInterpreterContract.languageFor(locale))
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SavedSignsUiState())

    suspend fun photo(requestId: String): ByteArray? = signs.photo(requestId)

    fun open(requestId: String) = app.openSign(requestId)

    fun readSign() = app.openInterpret()

    fun delete(requestId: String) {
        viewModelScope.launch { signs.delete(requestId) }
    }
}
