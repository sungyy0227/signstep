package com.koreansignswipe.data.mission

import com.koreansignswipe.domain.model.*
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HttpMissionJudgeAdapterTest {
    private val id = "12345678-1234-4234-8234-123456789abc"

    private fun body(verdict: String = "MATCH", reason: String = "MATCHED", attempt: String = id) =
        """{"attemptId":"$attempt","missionId":"pharmacy","verdict":"$verdict","reasonCode":"$reason","policyVersion":"field-v1-draft","modelVersion":"jev-1.14.0"}"""

    private fun evaluate(status: Int = 200, text: String = body(), retry: String? = null) =
        runBlocking {
            HttpMissionJudgeAdapter(
                    MissionHttpTransport { fields, photo, token ->
                        assertEquals(setOf("missionId", "missionVersion", "attemptId"), fields.keys)
                        assertEquals("missions-v1", fields["missionVersion"])
                        assertEquals("fixture", token)
                        assertArrayEquals(byteArrayOf(1, 2), photo)
                        MissionHttpResponse(status, text, retry)
                    }
                )
                .evaluate("pharmacy", "missions-v1", id, byteArrayOf(1, 2), "fixture")
        }

    @Test
    fun exhaustedCreditsKeepServerBalanceForSameAttemptRetry() {
        val result = evaluate(402, """{"error":{"code":"CREDITS_EXHAUSTED","retryable":true},"balance":{"dailyFreeRemaining":0,"dailyFreeLimit":3,"rewardCredits":0,"resetsAt":"2026-10-28T15:00:00.000Z","adsMode":"demo"}}""") as MissionEvaluationResult.Error
        assertEquals(MissionError.CREDITS_EXHAUSTED, result.code)
        assertTrue(result.retryable)
        assertEquals(0, result.balance!!.total)
        assertEquals(1793199600000L, result.balance!!.resetsAt)
    }

    @Test
    fun successAndInsufficientAreDifferent() {
        assertEquals(
            MissionVerdict.MATCH,
            (evaluate() as MissionEvaluationResult.Success).evaluation.verdict,
        )
        assertEquals(
            MissionVerdict.INSUFFICIENT,
            (evaluate(text = body("INSUFFICIENT", "LOW_CONFIDENCE"))
                    as MissionEvaluationResult.Success)
                .evaluation
                .verdict,
        )
    }

    @Test
    fun invalidEnumMismatchedAttemptAndReasonAreRejected() {
        for (b in
            listOf(
                body("YES"),
                body(attempt = "old"),
                body("MATCH", "LOW_CONFIDENCE"),
                "{}",
                body().replace("jev-1.14.0", "unknown"),
            )) assertEquals(
            MissionError.INVALID_RESPONSE,
            (evaluate(text = b) as MissionEvaluationResult.Error).code,
        )
    }

    @Test
    fun expiredBudgetAndRateLimitAreNotWrongAnswers() {
        for ((status, code, expected) in
            listOf(
                Triple(403, "ACCESS_EXPIRED", MissionError.ACCESS_EXPIRED),
                Triple(503, "BUDGET_EXHAUSTED", MissionError.BUDGET_EXHAUSTED),
                Triple(429, "RATE_LIMITED", MissionError.RATE_LIMITED),
            )) {
            val e =
                evaluate(status, """{"error":{"code":"$code","retryable":true}}""", "999999")
                    as MissionEvaluationResult.Error
            assertEquals(expected, e.code)
            assertEquals(86400, e.retryAfterSeconds)
        }
    }

    @Test
    fun persistedErrorCannotBeRetriedAndPendingCan() {
        assertFalse(
            (evaluate(504, """{"error":{"code":"UPSTREAM_TIMEOUT","retryable":false}}""")
                    as MissionEvaluationResult.Error)
                .retryable
        )
        val pending =
            evaluate(409, """{"error":{"code":"IN_PROGRESS","retryable":true}}""", "2")
                as MissionEvaluationResult.Error
        assertTrue(pending.retryable)
        assertEquals(2, pending.retryAfterSeconds)
    }

    @Test
    fun networkAndTimeoutHaveRecoverableSameAttempt() = runBlocking {
        for ((exception, code) in
            listOf(
                UnknownHostException() to MissionError.OFFLINE,
                SocketTimeoutException() to MissionError.TIMEOUT,
            )) {
            val result =
                HttpMissionJudgeAdapter(MissionHttpTransport { _, _, _ -> throw exception })
                    .evaluate("pharmacy", "missions-v1", id, byteArrayOf(), "fixture")
                    as MissionEvaluationResult.Error
            assertEquals(code, result.code)
            assertTrue(result.retryable)
        }
    }
}
