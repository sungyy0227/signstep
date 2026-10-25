package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.LocalDateKey
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SRS 5.4 / STK-01..08 from the prototype's `L.streak` and `weekKeys`. */
class StreakPolicyTest {
    private val today = LocalDate.of(2026, 10, 25) // a Sunday

    private fun days(vararg pairs: Pair<String, Int>) = pairs.associate { (date, count) -> LocalDateKey(date) to count }

    @Test fun firstClassificationOfDayStartsStudyDay() { // STK-01
        val summary = StreakPolicy.summarize(days("2026-10-23" to 4, "2026-10-24" to 2, "2026-10-25" to 1), today)
        assertEquals("yesterday's run plus today", 3, summary.current)
        assertEquals(1, summary.todayCount)
        assertFalse(summary.goalMet)
        assertEquals(9, summary.toGo)
    }

    @Test fun yesterdayKeepsStreakUntilTodayEnds() { // STK-02
        val summary = StreakPolicy.summarize(days("2026-10-23" to 4, "2026-10-24" to 2), today)
        assertEquals(2, summary.current)
        assertEquals(0, summary.todayCount)
        val sunday = summary.week.last()
        assertTrue(sunday.isToday)
        assertFalse("today is still open", sunday.studied)
    }

    @Test fun twoDayGapResetsToZero() { // STK-03
        val summary = StreakPolicy.summarize(days("2026-10-20" to 3, "2026-10-21" to 3, "2026-10-22" to 3, "2026-10-23" to 12), today)
        assertEquals(0, summary.current)
        assertEquals("the best run stays", 4, summary.best)
    }

    @Test fun bestStreakAcrossHistory() { // STK-08
        val summary = StreakPolicy.summarize(days(
            "2026-09-28" to 1, "2026-09-29" to 1, "2026-09-30" to 1, "2026-10-01" to 1, "2026-10-02" to 1, // 5, across a month end
            "2026-10-10" to 2, "2026-10-11" to 2,
            "2026-10-24" to 10, "2026-10-25" to 10,
        ), today)
        assertEquals(2, summary.current)
        assertEquals(5, summary.best)
        assertTrue(summary.goalMet)
        assertEquals(0, summary.toGo)
    }

    @Test fun weekRunsMondayToSundayWithFutureDays() {
        val wednesday = LocalDate.of(2026, 10, 21)
        val week = StreakPolicy.summarize(days("2026-10-19" to 1, "2026-10-21" to 3), wednesday).week
        assertEquals((19..25).map { LocalDate.of(2026, 10, it) }, week.map { it.date })
        assertEquals(listOf(true, false, true, false, false, false, false), week.map { it.studied })
        assertEquals(listOf(false, false, true, false, false, false, false), week.map { it.isToday })
        assertEquals(listOf(false, false, false, true, true, true, true), week.map { it.isFuture })
    }

    @Test fun calendarMarksGoalStudiedTodayFuture() { // AC-28
        val month = StreakPolicy.month(days("2026-10-01" to 10, "2026-10-24" to 3), YearMonth.of(2026, 10), today)
        assertEquals(31, month.size)
        assertEquals(10, month[0].count)
        assertEquals(3, month[23].count)
        assertTrue(month[24].isToday)
        assertTrue(month[25].isFuture)
        assertFalse(month[23].isFuture)
    }
}
