package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCards.FOOD
import com.koreansignswipe.fixtures.FixtureCards.PLACES
import com.koreansignswipe.fixtures.FixtureCards.SHOPS
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SelectionPolicyTest {
    private val now = 1_000_000_000L
    private val cards = FixtureCards.all

    private fun ids(vararg raw: String) = raw.map(::CardId)
    /** REVIEW is level 1 and KNOWN level 3 unless a level is given. */
    private fun record(raw: String, status: LearningStatus, nextReviewAtMs: Long, level: Int = if (status == REVIEW) 1 else 3) =
        CardId(raw) to LearningRecord(CardId(raw), level, nextReviewAtMs, nextReviewAtMs - 1, 0, 0, status == REVIEW)
    private fun select(records: Map<CardId, LearningRecord>, request: SessionRequest, at: Long = now) =
        SelectionPolicy.select(cards, records, request, at)

    @Test fun dueWordsComeFirstByLowestLevelThenNewWords() { // SEL-01 with AC-29
        val records = mapOf(
            record("g01", KNOWN, now),
            record("g02", KNOWN, now + 1),
            record("g03", REVIEW, now),
            record("g05", REVIEW, now - 5),
            record("g06", KNOWN, now - 9, level = 5),
            record("g07", REVIEW, now - 1, level = 2),
        )
        assertEquals(
            ids("g05", "g03", "g07", "g01", "g06", "g04", "g08", "g09", "g10"),
            select(records, SessionRequest.NewInCategory(FOOD)),
        )
    }

    @Test fun reviewMeansLevelsOneAndTwo() { // AC-29
        val records = mapOf(record("g01", REVIEW, now + 9, level = 2), record("g02", KNOWN, now + 1, level = 3), record("g03", REVIEW, now + 5))
        assertEquals(ids("g03", "g01"), select(records, SessionRequest.Review(ReviewScope.All)))
    }

    @Test fun dueBoundaryIncludesExactInstant() { // SEL-02
        val records = mapOf(record("g01", REVIEW, now))
        val request = SessionRequest.NewInCategory(FOOD)
        assertFalse(CardId("g01") in select(records, request, now - 1))
        assertEquals(CardId("g01"), select(records, request, now).first())
        assertEquals(CardId("g01"), select(records, request, now + 1).first())
    }

    @Test fun sessionSizeIsActualCountCappedAtTen() { // SEL-03
        listOf(0 to 0, 1 to 1, 9 to 9, 10 to 10, 11 to 10).forEach { (available, expected) ->
            val synthetic = FixtureCards.synthetic(available)
            val request = SessionRequest.NewInCategory(synthetic.firstOrNull()?.categoryId ?: FOOD)
            val selected = SelectionPolicy.select(synthetic, emptyMap(), request, now)
            assertEquals("$available candidates", expected, selected.size)
            assertEquals(synthetic.take(expected).map { it.id }, selected)
        }
    }

    @Test fun outOfScopeDeletedAndDuplicateIdsAreExcluded() { // SEL-04
        assertEquals(ids("g15", "g18", "g20"), select(emptyMap(), SessionRequest.NewInCategory(PLACES)))
        val records = mapOf(record("g01", REVIEW, now), record("g12", REVIEW, now), record("g99", REVIEW, now))
        assertEquals(ids("g01", "g12"), select(records, SessionRequest.Review(ReviewScope.All)))
        val scoped = ReviewScope.Session(SessionId("s1"), ids("g12", "g01", "g01", "g99"))
        assertEquals(ids("g01", "g12"), select(records, SessionRequest.Review(scoped)))
        val duplicatedCatalog = cards + cards.first()
        assertEquals(ids("g01", "g12"), SelectionPolicy.select(duplicatedCatalog, records, SessionRequest.Review(ReviewScope.All), now))
    }

    @Test fun notYetDueReviewOnlyInManualReview() { // SEL-05
        val records = mapOf(record("g01", REVIEW, now + 1_000))
        assertFalse(CardId("g01") in select(records, SessionRequest.NewInCategory(FOOD)))
        assertEquals(ids("g01"), select(records, SessionRequest.Review(ReviewScope.All)))
    }

    @Test fun browseKeepsWholeSetInIdOrder() { // SEL-06
        val records = mapOf(record("g04", KNOWN, now + 5), record("g02", REVIEW, now + 9), record("g11", KNOWN, now - 1))
        assertEquals(cards.filter { it.categoryId == FOOD }.map { it.id }, select(records, SessionRequest.Browse(FOOD, 0)))
        assertEquals(ids("g11", "g12", "g13", "g14", "g16", "g17", "g19"), select(records, SessionRequest.Browse(SHOPS, 0)))
        assertEquals(emptyList<CardId>(), select(records, SessionRequest.Browse(PLACES, 1)))
        val synthetic = FixtureCards.synthetic(15)
        assertEquals(synthetic.drop(10).map { it.id },
            SelectionPolicy.select(synthetic.reversed(), emptyMap(), SessionRequest.Browse(synthetic[0].categoryId, 1), now))
    }

    @Test fun sameReviewTimeOrdersById() { // SEL-07
        val records = mapOf(record("g15", REVIEW, now), record("g07", REVIEW, now), record("g02", REVIEW, now))
        assertEquals(ids("g02", "g07", "g15"), select(records, SessionRequest.Review(ReviewScope.All)))
        assertEquals(ids("g02", "g07", "g15"), SelectionPolicy.select(cards.reversed(), records, SessionRequest.Review(ReviewScope.All), now))
    }

    @Test fun sessionReviewSkipsCardsNowKnown() { // SEL-08
        val records = mapOf(record("g01", REVIEW, now + 10), record("g02", KNOWN, now + 20))
        val scope = ReviewScope.Session(SessionId("s1"), ids("g01", "g02"))
        assertEquals(ids("g01"), select(records, SessionRequest.Review(scope)))
    }

    @Test fun intervalsAreExactEpochMillisInEveryTimeZone() { // SEL-09
        // 01:30 EST, half an hour before the 2026 US spring-forward gap.
        val classifiedAt = Instant.parse("2026-03-08T06:30:00Z").toEpochMilli()
        val original = TimeZone.getDefault()
        try {
            listOf("UTC", "America/New_York", "Asia/Seoul", "Australia/Lord_Howe").forEach { zone ->
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                val started = LearningReducer.reduce(LearningState.EMPTY,
                    LearningCommand.StartSession(SessionRequest.NewInCategory(FOOD), ids("g01")), classifiedAt, SessionId("s"))
                val state = (started as TransitionResult.Applied).next
                val after = (LearningReducer.reduce(state, LearningCommand.Classify(SessionId("s"), CardId("g01"), REVIEW),
                    classifiedAt, null) as TransitionResult.Applied).next
                val next = after.records.getValue(CardId("g01")).nextReviewAtMs
                assertEquals(zone, classifiedAt + 86_400_000L, next)
                assertFalse(zone, CardId("g01") in select(after.records, SessionRequest.NewInCategory(FOOD), next - 1))
                assertEquals(zone, CardId("g01"), select(after.records, SessionRequest.NewInCategory(FOOD), next).first())
                // A clock moved back before the classification never makes it due or rewrites it.
                assertFalse(zone, CardId("g01") in select(after.records, SessionRequest.NewInCategory(FOOD), classifiedAt - 3_600_000L))
                assertEquals(next, after.records.getValue(CardId("g01")).nextReviewAtMs)
            }
        } finally {
            TimeZone.setDefault(original)
        }
        val newYork = ZoneId.of("America/New_York")
        val localBefore = Instant.ofEpochMilli(classifiedAt).atZone(newYork).toLocalTime()
        val localAfter = Instant.ofEpochMilli(classifiedAt + 86_400_000L).atZone(newYork).toLocalTime()
        assertNotEquals("24 h is not 'same wall time tomorrow' across DST", localBefore, localAfter)
    }
}
