package com.koreansignswipe.quiz

import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.CommitLearningResult
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningStatus.KNOWN
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.QuizMode
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StudyMethod
import com.koreansignswipe.domain.policy.QuizSelectionPolicy
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.FixtureQuizBank
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import com.koreansignswipe.ui.navigation.Route
import com.koreansignswipe.ui.quiz.OptionLook
import com.koreansignswipe.ui.quiz.QuizStage
import com.koreansignswipe.ui.quiz.QuizViewModel
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** SC-11..13 and MCQ-09..12 / AC-31..32 at the screen boundary. */
class QuizViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private class GatedStore(val inner: InMemoryLearningStore = InMemoryLearningStore()) : LearningStore by inner {
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun commit(change: LearningChange): CommitLearningResult {
            gate?.await()
            return inner.commit(change)
        }
    }

    private val seed = 11
    private val store = GatedStore()
    private val preferences = FakePreferencesStore()
    private val app = AppCoordinator(store, preferences).also { it.openQuiz() }
    private val learning = LearningCoordinator(ExecuteLearningCommand(store, FixtureCatalog(), FixedClock(1_000L), SequenceIds()))
    private val languages = FakeAppLanguagePort()
    private val localizedBank = object : com.koreansignswipe.domain.port.QuizBankPort {
        override suspend fun readBank(locale: com.koreansignswipe.domain.model.LearnerLocale): com.koreansignswipe.domain.model.QuizBankResult =
            com.koreansignswipe.domain.model.QuizBankResult.Loaded(FixtureQuizBank.BANK.copy(items = FixtureQuizBank.BANK.items.map {
                if (locale.language == "ja") it.copy(prompt = "日本語: " + it.prompt) else it
            }))
    }
    private val viewModel by lazy { QuizViewModel(store, FixtureCatalog(), localizedBank, preferences, learning, app, Random(seed), languages) }
    private val ui get() = viewModel.uiState.value

    /** The same quiz the screen builds from a fresh store with this seed. */
    private fun plan(mode: QuizMode = QuizMode.RANDOM) =
        QuizSelectionPolicy.build(mode, null, FixtureCards.all, emptyMap(), FixtureQuizBank.BANK, FixtureQuizBank.MEANINGS, Random(seed))

    private fun question() = ui.question ?: error("expected a question, got $ui")

    @Test fun languageChangeUpdatesPromptButKeepsQuestionChoicesAndGrading() {
        runBlocking { preferences.chooseQuizGrading(QuizGrading.CHECK) }
        viewModel.open()
        viewModel.start()
        viewModel.pick(2)
        val before = question()
        val saved = store.inner.snapshot
        languages.choose(com.koreansignswipe.platform.locale.LanguageChoice.Explicit("ja"))
        assertEquals("日本語: " + before.prompt, question().prompt)
        assertEquals(before.options, question().options)
        assertEquals(before.index, question().index)
        assertEquals(before.canCheck, question().canCheck)
        assertEquals(saved, store.inner.snapshot)
        viewModel.check()
        val checked = question()
        val afterSave = store.inner.snapshot
        languages.choose(com.koreansignswipe.platform.locale.LanguageChoice.Explicit("en"))
        assertEquals(before.prompt, question().prompt)
        assertEquals(checked.correct, question().correct)
        assertEquals(checked.options, question().options)
        assertEquals(afterSave, store.inner.snapshot)
    }

    @Test fun startShowsCountsPerModeAndCategory() { // MCQ-01..03, 07
        viewModel.open()
        assertEquals(QuizStage.START, ui.stage)
        assertEquals(listOf(20, 0, 10), ui.start.modes.map { it.count })
        viewModel.setMode(QuizMode.MISTAKE)
        assertEquals(0, ui.start.available)
        assertFalse("no mistakes, no quiz", ui.start.canStart)
        viewModel.setMode(QuizMode.CATEGORY)
        assertEquals(listOf(10, 7, 3), ui.start.categories.map { it.count })
        viewModel.setCategory(FixtureCards.PLACES)
        assertEquals(3, ui.start.available)
        assertEquals("only three questions", 3, ui.start.length)
    }

    @Test fun answerCommitsOnceEvenOnDoubleTap() { // MCQ-09
        viewModel.open()
        viewModel.start()
        assertEquals(10, question().total)
        store.gate = CompletableDeferred()
        viewModel.pick(0)
        viewModel.pick(0)
        viewModel.pick(1)
        store.gate!!.complete(Unit)
        assertEquals(1, store.inner.commits)
        assertEquals(1, store.inner.snapshot.state.history.size)
        assertTrue(question().answered)
    }

    @Test fun quizAnswerCountsTowardStudyDay() { // AC-32
        viewModel.open()
        viewModel.start()
        val first = plan().questions.first()
        viewModel.pick(first.answerIndex)
        val state = store.inner.snapshot.state
        assertEquals(mapOf(LocalDateProvider.UTC.dateOf(1_000L) to 1), state.studyDays)
        assertEquals(StudyMethod.QUIZ, state.history.single().method)
        assertEquals("a first right quiz answer is level 2", 2, state.records.getValue(first.cardId).level)
        assertEquals(OptionLook.CORRECT, question().options[first.answerIndex].look)
        assertEquals(true, question().correct)
        assertEquals("Meaning of " + FixtureCards.all.first { it.id == first.cardId }.koreanText, question().feedback?.meaning)
    }

    @Test fun checkModeSubmitsOnlyOnConfirm() { // MCQ-12
        runBlocking { preferences.chooseQuizGrading(QuizGrading.CHECK) }
        viewModel.open()
        viewModel.start()
        viewModel.pick(0)
        assertEquals("a pick alone saves nothing", 0, store.inner.commits)
        assertEquals(OptionLook.PICKED, question().options[0].look)
        viewModel.pick(2)
        assertEquals(OptionLook.PICKED, question().options[2].look)
        assertEquals(OptionLook.PLAIN, question().options[0].look)
        viewModel.check()
        assertEquals(1, store.inner.commits)
        val first = plan().questions.first()
        assertEquals(first.optionIds[2] == first.cardId, question().correct)
    }

    @Test fun wrongAnswerShowsBothAndStartsAtLevelOne() { // MCQ-11
        viewModel.open()
        viewModel.start()
        val first = plan().questions.first()
        val wrong = (first.answerIndex + 1) % 4
        viewModel.pick(wrong)
        assertEquals(OptionLook.WRONG, question().options[wrong].look)
        assertEquals(OptionLook.CORRECT, question().options[first.answerIndex].look)
        assertEquals(1, store.inner.snapshot.state.records.getValue(first.cardId).level)
        assertEquals(false, question().correct)
    }

    @Test fun leavingMidQuizKeepsAnswered() { // MCQ-10
        viewModel.open()
        viewModel.start()
        viewModel.pick(0)
        viewModel.next()
        viewModel.leave()
        assertTrue("answers exist, so ask first", ui.leavePrompt)
        viewModel.cancelLeave()
        assertEquals(QuizStage.QUESTION, ui.stage)
        viewModel.leave()
        viewModel.confirmLeave()
        assertEquals(Route.Home, app.route.value)
        assertEquals("only the submitted answer was saved", 1, store.inner.snapshot.state.records.size)
    }

    @Test fun resultShowsAccuracyAndReviewsWrongWords() {
        viewModel.open()
        viewModel.setMode(QuizMode.CATEGORY)
        viewModel.setCategory(FixtureCards.PLACES)
        viewModel.start()
        val questions = QuizSelectionPolicy.build(QuizMode.CATEGORY, FixtureCards.PLACES, FixtureCards.all, emptyMap(), FixtureQuizBank.BANK,
            FixtureQuizBank.MEANINGS, Random(seed)).questions
        questions.forEachIndexed { index, q ->
            viewModel.pick(if (index == 0) (q.answerIndex + 1) % 4 else q.answerIndex)
            viewModel.next()
        }
        assertEquals(QuizStage.RESULT, ui.stage)
        val result = ui.result!!
        assertEquals(Triple(2, 3, 67), Triple(result.correct, result.total, result.rate))
        assertEquals(listOf(FixtureCards.all.first { it.id == questions[0].cardId }.koreanText), result.wrong.map { it.korean })
        viewModel.reviewWrong()
        val session = store.inner.snapshot.state.session!!
        assertEquals(listOf(questions[0].cardId), session.cardIds)
        assertTrue((session.origin as SessionRequest.Review).scope is ReviewScope.Session)
        assertEquals(Route.Learning(session.id), app.route.value)
    }

    @Test fun quizAnswerEndsTheSwipeUndo() {
        runBlocking {
            learning.startSession(SessionRequest.NewInCategory(FixtureCards.FOOD))
            learning.submit(com.koreansignswipe.domain.model.LearningCommand.Classify(store.inner.snapshot.state.session!!.id, CardId("g01"), KNOWN))
        }
        assertTrue(learning.undoToken.value != null)
        viewModel.open()
        viewModel.start()
        viewModel.pick(0)
        assertNull(learning.undoToken.value)
    }

    @Test fun unreadableBankCannotStart() {
        val broken = QuizViewModel(store, FixtureCatalog(), FixtureQuizBank(failure = com.koreansignswipe.domain.model.CatalogFailure.MISSING),
            preferences, learning, app, Random(seed), FakeAppLanguagePort())
        broken.open()
        assertTrue(broken.uiState.value.unavailable)
        assertFalse(broken.uiState.value.start.canStart)
    }

}
