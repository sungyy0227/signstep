package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.DayMark
import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.model.StreakSummary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * SRS 5.4, as the prototype's `L.streak`: a day counts once it has at least one saved choice. The
 * current streak runs back from today, or from yesterday while today has nothing yet (STK-02); the
 * best is the longest run anywhere in the saved days. Weeks start on Monday.
 */
object StreakPolicy {
    const val DAILY_GOAL = 10

    fun summarize(studyDays: Map<LocalDateKey, Int>, today: LocalDate, goal: Int = DAILY_GOAL): StreakSummary {
        val studied = studyDays.filterValues { it > 0 }.keys.map { it.toLocalDate() }.toSortedSet()
        var cursor = if (today in studied) today else today.minusDays(1)
        var current = 0
        while (cursor in studied) {
            current++
            cursor = cursor.minusDays(1)
        }
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (day in studied) {
            run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
            best = maxOf(best, run)
            previous = day
        }
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = (0L until 7L).map { mark(studyDays, monday.plusDays(it), today) }
        return StreakSummary(current, best, studyDays[LocalDateKey.of(today)] ?: 0, goal, week)
    }

    /** Every day of [month], for SC-10's calendar. */
    fun month(studyDays: Map<LocalDateKey, Int>, month: YearMonth, today: LocalDate): List<DayMark> =
        (1..month.lengthOfMonth()).map { mark(studyDays, month.atDay(it), today) }

    private fun mark(studyDays: Map<LocalDateKey, Int>, date: LocalDate, today: LocalDate) =
        DayMark(date, studyDays[LocalDateKey.of(date)] ?: 0, isToday = date == today, isFuture = date.isAfter(today))
}
