package com.koreansignswipe.domain.model

import java.time.LocalDate

/**
 * A local calendar day `yyyy-MM-dd`, taken in the device's time zone when a choice is saved (STK-07).
 * Saved keys are never recomputed, even after the time zone changes.
 */
@JvmInline value class LocalDateKey(val value: String) : Comparable<LocalDateKey> {
    fun toLocalDate(): LocalDate = LocalDate.parse(value)
    override fun compareTo(other: LocalDateKey): Int = value.compareTo(other.value)
    override fun toString(): String = value

    companion object {
        private val PATTERN = Regex("\\d{4}-\\d{2}-\\d{2}")

        fun of(date: LocalDate) = LocalDateKey(date.toString())

        /** A real calendar date in `yyyy-MM-dd` form; anything else in saved data is damage. */
        fun isValid(raw: String): Boolean = PATTERN.matches(raw) && runCatching { LocalDate.parse(raw) }.isSuccess
    }
}

/** One day on the week strip or the month calendar. */
data class DayMark(val date: LocalDate, val count: Int, val isToday: Boolean, val isFuture: Boolean) {
    val studied: Boolean get() = count > 0
}

/** SRS 5.4: consecutive study days ending today (or yesterday while today is still open), the best run and today's goal. */
data class StreakSummary(
    val current: Int,
    val best: Int,
    val todayCount: Int,
    val goal: Int,
    val week: List<DayMark>,
) {
    val goalMet: Boolean get() = todayCount >= goal
    val toGo: Int get() = (goal - todayCount).coerceAtLeast(0)
}
