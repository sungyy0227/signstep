package com.koreansignswipe.domain.application

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ObserveReviewAvailabilityTest {
    private fun rec(raw: String, next: Long) = LearningRecord(CardId(raw), 3, next, 0L, 1, 0, false)

    @Test fun nextChangeIsTheEarliestDueTimeStillAhead() {
        val records = listOf(rec("g01", 500L), rec("g02", 2_000L), rec("g03", 1_500L), rec("g04", 1_000L))
        assertEquals("a card due exactly now is already ready", 1_500L, ObserveReviewAvailability.nextDueAfter(records, 1_000L))
        assertNull(ObserveReviewAvailability.nextDueAfter(records, 2_000L))
        assertNull(ObserveReviewAvailability.nextDueAfter(emptyList(), 0L))
    }
}
