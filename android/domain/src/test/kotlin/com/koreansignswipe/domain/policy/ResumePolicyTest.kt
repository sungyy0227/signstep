package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.LearningCommand.Classify
import com.koreansignswipe.domain.model.LearningCommand.StartSession
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.LearningStatus.REVIEW
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.TransitionResult
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.fixtures.FixtureCards.FOOD
import org.junit.Assert.assertEquals
import org.junit.Test

class ResumePolicyTest {
    private val s1 = SessionId("s1")
    private val g01 = CardId("g01")
    private val active = (LearningReducer.reduce(LearningState.EMPTY,
        StartSession(SessionRequest.NewInCategory(FOOD), listOf(g01, CardId("g02"))), 1_000L, s1) as TransitionResult.Applied).next
    private val pending = (LearningReducer.reduce(active, Classify(s1, g01, REVIEW), 1_000L, null) as TransitionResult.Applied).next

    private fun loaded(state: LearningState) = ReadLearningResult.Loaded(VersionedLearning(3L, state))

    @Test fun readFailureIsNeverAnEmptyStart() {
        assertEquals(ResumeTarget.ReadFailure(StoreFailure.CORRUPTED),
            ResumePolicy.resolve(ReadLearningResult.Unavailable(StoreFailure.CORRUPTED), onboardingComplete = true))
        assertEquals(ResumeTarget.ReadFailure(StoreFailure.CORRUPTED),
            ResumePolicy.resolve(loaded(active.copy(pendingAnswer = CardId("g02"))), onboardingComplete = true))
    }

    @Test fun pendingAnswerWinsOverOnboardingAndHome() {
        assertEquals(ResumeTarget.AnswerPending(s1, g01), ResumePolicy.resolve(loaded(pending), onboardingComplete = false))
        assertEquals(ResumeTarget.AnswerPending(s1, g01), ResumePolicy.resolve(loaded(pending), onboardingComplete = true))
    }

    @Test fun withoutPendingAnswerOnboardingThenHome() {
        assertEquals(ResumeTarget.Onboarding, ResumePolicy.resolve(loaded(LearningState.EMPTY), onboardingComplete = false))
        assertEquals(ResumeTarget.Home, ResumePolicy.resolve(loaded(LearningState.EMPTY), onboardingComplete = true))
        assertEquals(ResumeTarget.Home, ResumePolicy.resolve(loaded(active), onboardingComplete = true))
    }
}
