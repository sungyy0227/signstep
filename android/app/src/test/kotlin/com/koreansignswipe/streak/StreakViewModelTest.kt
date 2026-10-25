package com.koreansignswipe.streak

import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.ui.streak.StreakMessage
import com.koreansignswipe.ui.streak.StreakViewModel
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** SC-10 Study streak: hero, month stats and the month calendar from the saved study days (AC-28). */
class StreakViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val now = ZonedDateTime.of(2026, 10, 25, 3, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
    private fun days(vararg pairs: Pair<String, Int>) = pairs.associate { (d, n) -> LocalDateKey(d) to n }

    private fun viewModel(studyDays: Map<LocalDateKey, Int>): Pair<StreakViewModel, AppCoordinator> {
        val store = InMemoryLearningStore(VersionedLearning(1L, LearningState(studyDays = studyDays)))
        val app = AppCoordinator(store, FakePreferencesStore()).also { it.openStreak() }
        return StreakViewModel(store, FixedClock(now), LocalDateProvider.UTC, app) to app
    }

    @Test fun calendarMarksGoalStudiedTodayFuture() { // AC-28
        val (vm, _) = viewModel(days("2026-09-30" to 2, "2026-10-01" to 10, "2026-10-24" to 3, "2026-10-25" to 1))
        val ui = vm.uiState.value
        assertEquals(YearMonth.of(2026, 10), ui.month)
        assertEquals(31, ui.days.size)
        assertEquals(10, ui.days[0].count)
        assertTrue(ui.days[23].studied)
        assertTrue(ui.days[24].isToday)
        assertTrue(ui.days[25].isFuture)
        assertEquals(2, ui.summary.current)
        assertEquals(2, ui.summary.best)
        assertEquals("days studied in October", 3, ui.studiedDays)
        assertEquals("choices in October", 14, ui.signs)
        assertEquals(StreakMessage.TOMORROW, ui.message)
    }

    @Test fun monthsGoBackToTheFirstStudiedMonthAndNotPastToday() {
        val (vm, _) = viewModel(days("2026-09-30" to 2, "2026-10-25" to 1))
        assertTrue(vm.uiState.value.canPrevious)
        assertFalse("no future months", vm.uiState.value.canNext)
        vm.previousMonth()
        assertEquals(YearMonth.of(2026, 9), vm.uiState.value.month)
        assertFalse("nothing before the first study day", vm.uiState.value.canPrevious)
        vm.previousMonth()
        assertEquals(YearMonth.of(2026, 9), vm.uiState.value.month)
        vm.nextMonth()
        assertEquals(YearMonth.of(2026, 10), vm.uiState.value.month)
    }

    @Test fun heroMessageFollowsToday() {
        assertEquals(StreakMessage.START, viewModel(emptyMap()).first.uiState.value.message)
        assertEquals(StreakMessage.KEEP_GOING, viewModel(days("2026-10-24" to 3)).first.uiState.value.message)
    }

    @Test fun backReturnsHome() {
        val (vm, app) = viewModel(emptyMap())
        vm.back()
        assertEquals(Route.Home, app.route.value)
    }
}
