package com.koreansignswipe.ui.streak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.koreansignswipe.domain.model.DayMark
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.StreakSummary
import com.koreansignswipe.domain.policy.StreakPolicy
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.ui.navigation.AppCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** The hero line: start a streak, keep it today, or come back tomorrow. */
enum class StreakMessage { START, KEEP_GOING, TOMORROW }

data class StreakUiState(
    val loading: Boolean = true,
    val readFailure: Boolean = false,
    val summary: StreakSummary = StreakSummary(0, 0, 0, StreakPolicy.DAILY_GOAL, emptyList()),
    val message: StreakMessage = StreakMessage.START,
    val month: YearMonth = YearMonth.of(1970, 1),
    val days: List<DayMark> = emptyList(),
    /** Days with at least one choice in [month]. */
    val studiedDays: Int = 0,
    /** Choices saved in [month]. */
    val signs: Int = 0,
    val canPrevious: Boolean = false,
    val canNext: Boolean = false,
)

/**
 * SC-10 Study streak, read-only: the current and best streak, this month's study days and choices, and a
 * month calendar that can go back to the first studied month but never past the current one. No
 * notifications, badges or automatic sessions.
 */
@HiltViewModel
class StreakViewModel @Inject constructor(
    store: LearningStore,
    private val clock: EpochClock,
    private val dates: LocalDateProvider,
    private val app: AppCoordinator,
    activity: com.koreansignswipe.domain.port.StudyActivityPort = com.koreansignswipe.domain.port.LearningStudyActivity(store),
) : ViewModel() {
    /** Months back from the current one. */
    private val monthsBack = MutableStateFlow(0)

    val uiState: StateFlow<StreakUiState> = combine(activity.observeDays(), monthsBack) { read, back ->
        val studyDays = read
            ?: return@combine StreakUiState(loading = false, readFailure = true)
        val today = dates.dateOf(clock.nowMs()).toLocalDate()
        val current = YearMonth.from(today)
        val earliest = studyDays.keys.minOrNull()?.let { YearMonth.from(it.toLocalDate()) } ?: current
        val month = current.minusMonths(back.toLong()).coerceAtLeast(earliest)
        val days = StreakPolicy.month(studyDays, month, today)
        val summary = StreakPolicy.summarize(studyDays, today)
        StreakUiState(
            loading = false,
            summary = summary,
            message = when {
                summary.current == 0 -> StreakMessage.START
                summary.todayCount > 0 -> StreakMessage.TOMORROW
                else -> StreakMessage.KEEP_GOING
            },
            month = month,
            days = days,
            studiedDays = days.count { it.studied },
            signs = days.sumOf { it.count },
            canPrevious = month > earliest,
            canNext = month < current,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, StreakUiState())

    fun previousMonth() {
        if (uiState.value.canPrevious) monthsBack.update { it + 1 }
    }

    fun nextMonth() {
        if (uiState.value.canNext) monthsBack.update { (it - 1).coerceAtLeast(0) }
    }

    fun back() {
        monthsBack.value = 0
        app.goHome()
    }
}
