package com.koreansignswipe.catalog

import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningRecord
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.MemoryStage
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.ui.catalog.DetailViewModel
import com.koreansignswipe.ui.catalog.DueLabel
import com.koreansignswipe.ui.catalog.RecordFilter
import com.koreansignswipe.ui.catalog.RecordsEmpty
import com.koreansignswipe.ui.catalog.RecordsViewModel
import com.koreansignswipe.ui.format.DateTimeFormatter
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.Route
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** SC-06 My words and SC-07 detail (QUIZ-11, AC-10): read-only views of the saved records. */
class RecordsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val hour = 3_600_000L
    private val day = 86_400_000L
    private val now = 100 * day
    private val clock = FixedClock(now)

    private fun rec(raw: String, level: Int, last: Long, next: Long, correct: Int = 0, wrong: Int = 0) =
        CardId(raw) to LearningRecord(CardId(raw), level, next, last, correct, wrong, wrong > 0)

    private val records = mapOf(
        rec("g03", 1, last = now - 3 * hour, next = now + 5 * hour - 1, wrong = 1),
        rec("g11", 3, last = now - hour, next = now + 3 * day, correct = 1),
        rec("g01", 5, last = now - hour, next = now - 1, correct = 4, wrong = 1),
        rec("g15", 2, last = now - 2 * day, next = now + 1 * day + hour, correct = 1, wrong = 1),
    )

    private val store = InMemoryLearningStore(VersionedLearning(7L, LearningState(records = records)))
    private val app = AppCoordinator(store, FakePreferencesStore()).also { it.goHome() }
    private val viewModel by lazy { RecordsViewModel(store, FixtureCatalog(), clock, app, FakeAppLanguagePort()) }
    private val ui get() = viewModel.uiState.value

    @Test fun japaneseDatesUseYearMonthDayWithoutChangingTheInstant() {
        val epoch = java.time.Instant.parse("2026-10-25T05:20:00Z").toEpochMilli()
        assertEquals("2026年10月25日 14:20", DateTimeFormatter.format(epoch, Locale.JAPAN, ZoneId.of("Asia/Seoul")))
        assertEquals("2026年10月25日 05:20", DateTimeFormatter.format(epoch, Locale.JAPAN, ZoneId.of("UTC")))
    }

    @Test fun chineseDatesUseYearMonthDayForBothScripts() {
        val epoch = java.time.Instant.parse("2026-10-25T05:20:00Z").toEpochMilli()
        for (tag in listOf("zh-CN", "zh-TW")) {
            assertEquals("2026年10月25日 14:20", DateTimeFormatter.format(epoch, Locale.forLanguageTag(tag), ZoneId.of("Asia/Seoul")))
            assertEquals("2026年10月25日 05:20", DateTimeFormatter.format(epoch, Locale.forLanguageTag(tag), ZoneId.of("UTC")))
        }
    }

    @Test fun recordsSortByLatestChoice() { // QUIZ-11: newest choice first, same time by id
        assertEquals(listOf("g01", "g11", "g03", "g15"), ui.rows.map { it.cardId.value })
        val first = ui.rows.first()
        assertEquals("커피", first.korean)
        assertEquals(MemoryStage.MASTERED, first.stage)
        assertEquals(5, first.level)
        assertEquals("Food & cafés", first.categoryName)
        assertTrue(first.known)
    }

    @Test fun dueLabelsCountHoursThenDays() {
        val due = ui.rows.associate { it.cardId.value to it.due }
        assertEquals(DueLabel.Now, due["g01"])
        assertEquals("partial hours round up", DueLabel.Hours(5), due["g03"])
        assertEquals(DueLabel.Days(3), due["g11"])
        assertEquals(DueLabel.Days(1), due["g15"])
    }

    @Test fun filtersDoNotMutateRecords() { // AC-10
        val before = store.snapshot
        assertEquals(Triple(4, 2, 2), Triple(ui.counts.all, ui.counts.toReview, ui.counts.known))
        viewModel.setFilter(RecordFilter.REVIEW)
        assertEquals(listOf("g03", "g15"), ui.rows.map { it.cardId.value })
        viewModel.setFilter(RecordFilter.KNOWN)
        assertEquals(listOf("g01", "g11"), ui.rows.map { it.cardId.value })
        assertEquals("filtering writes nothing", before, store.snapshot)
        assertEquals(0, store.commits)
    }

    @Test fun emptyListsSayWhy() {
        val fresh = RecordsViewModel(InMemoryLearningStore(), FixtureCatalog(), clock, app, FakeAppLanguagePort())
        assertEquals(RecordsEmpty.NOTHING_YET, fresh.uiState.value.empty)
        val onlyKnown = InMemoryLearningStore(VersionedLearning(0L, LearningState(records = mapOf(rec("g01", 3, now, now + day)))))
        val filtered = RecordsViewModel(onlyKnown, FixtureCatalog(), clock, app, FakeAppLanguagePort())
        filtered.setFilter(RecordFilter.REVIEW)
        assertEquals(RecordsEmpty.FILTER, filtered.uiState.value.empty)
        filtered.showAll()
        assertNull(filtered.uiState.value.empty)
    }

    @Test fun detailBackRestoresFilterAndScroll() {
        viewModel.setFilter(RecordFilter.REVIEW)
        viewModel.saveScroll(1, 24)
        viewModel.openDetail(CardId("g15"))
        assertEquals(Route.Detail(CardId("g15")), app.route.value)
        app.backFromDetail()
        assertEquals(Route.Records, app.route.value)
        assertEquals(RecordFilter.REVIEW, ui.filter)
        assertEquals(1 to 24, ui.scroll)
    }

    @Test fun sourceExplainsFictionalScene() {
        val detail = DetailViewModel(store, FixtureCatalog(), clock, app, ZoneId.of("Asia/Seoul"), FakeAppLanguagePort(device = listOf("en-GB")))
        detail.open(CardId("g01"))
        val state = detail.uiState.value ?: error("no detail")
        assertEquals("커피", state.korean)
        assertEquals("Meaning of 커피", state.meaning)
        assertEquals(MemoryStage.MASTERED, state.stage)
        assertEquals(4 to 1, state.correct to state.wrong)
        assertTrue("due one millisecond ago", state.readyToRevisit)
        assertTrue(state.source.fictional)
        assertEquals("ikseon-dong-seoul", state.source.location)
        assertEquals("JPEG encoding only; no cropping or text retouching.", state.source.modification)
        assertEquals(DateTimeFormatter.format(now - hour, Locale.UK, ZoneId.of("Asia/Seoul")), state.lastStudied)
        assertEquals(0, store.commits)

        detail.open(CardId("g11"))
        assertFalse(detail.uiState.value!!.readyToRevisit)
        detail.open(CardId("g20"))
        assertNull("no record, no detail", detail.uiState.value)
    }

    @Test fun datesUseTheDeviceZone() {
        val epoch = 1_792_905_600_000L // 2026-10-25T05:20:00Z
        assertEquals("25 Oct 2026, 14:20", DateTimeFormatter.format(epoch, Locale.UK, ZoneId.of("Asia/Seoul")))
        assertEquals("25 Oct 2026, 05:20", DateTimeFormatter.format(epoch, Locale.UK, ZoneId.of("UTC")))
    }
}
