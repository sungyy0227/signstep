package com.koreansignswipe.ui.guidance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.domain.port.FeatureGuideStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FeatureGuideUiState(val guide: FeatureGuide? = null, val indexOpen: Boolean = false)

@HiltViewModel
class FeatureGuidesViewModel @Inject constructor(private val store: FeatureGuideStore) : ViewModel() {
    private val mutable = MutableStateFlow(FeatureGuideUiState())
    val state = mutable.asStateFlow()
    private val acknowledged = mutableSetOf<FeatureGuide>()
    private var current: FeatureGuide? = null
    private var read: Job? = null
    private var generation = 0

    fun enter(guide: FeatureGuide) {
        read?.cancel()
        val token = ++generation
        current = guide
        mutable.value = FeatureGuideUiState()
        if (guide in acknowledged) return
        read = viewModelScope.launch {
            val seen = try { store.hasSeen(guide) } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { return@launch }
            if (token == generation && current == guide && !seen && guide !in acknowledged) {
                mutable.value = FeatureGuideUiState(guide)
            }
        }
    }

    fun leave(guide: FeatureGuide) {
        if (current != guide) return
        current = null
        ++generation
        read?.cancel()
        mutable.value = FeatureGuideUiState()
    }

    /** Confirm, skip, outside-tap and Back all acknowledge the same guide. No feature action is performed. */
    fun finish() {
        val guide = mutable.value.guide ?: return
        acknowledged += guide
        ++generation
        read?.cancel()
        mutable.value = FeatureGuideUiState()
        viewModelScope.launch {
            try { store.markSeen(guide) } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { /* Continue using the feature; this session still remembers it. */ }
        }
    }

    fun openIndex() {
        ++generation
        read?.cancel()
        mutable.value = FeatureGuideUiState(indexOpen = true)
    }

    fun closeIndex() { mutable.value = FeatureGuideUiState() }

    fun replay(guide: FeatureGuide) {
        ++generation
        read?.cancel()
        mutable.value = FeatureGuideUiState(guide)
    }
}
