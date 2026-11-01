package com.koreansignswipe.data.interpret

import com.koreansignswipe.data.mission.MissionHttpResponse
import com.koreansignswipe.data.mission.MissionHttpTransport
import com.koreansignswipe.domain.model.*
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** FR-38/41, IN-05: server answers become results or errors; nothing is substituted. */
class HttpSignInterpreterAdapterTest {
    private val id = "12345678-1234-4234-8234-123456789abc"

    private fun body(
        status: String = "IDENTIFIED",
        category: String? = "RESTAURANT",
        description: String? = "KOREAN_PORRIDGE",
        level: String? = "SPECIFIC",
        request: String = id,
        version: String = "shop-taxonomy-v1",
    ): String {
        fun q(v: String?) = v?.let { "\"$it\"" } ?: "null"
        return """{"requestId":"$request","status":"$status","categoryId":${q(category)},"descriptionId":${q(description)},"descriptionLevel":${q(level)},"taxonomyVersion":"$version","modelVersion":"gpt-6.1-terra"}"""
    }

    private fun interpret(status: Int = 200, text: String = body(), retry: String? = null, failure: Exception? = null) =
        runBlocking {
            HttpSignInterpreterAdapter(
                MissionHttpTransport { fields, photo, token ->
                    assertEquals(mapOf("taxonomyVersion" to "shop-taxonomy-v1", "requestId" to id), fields)
                    assertEquals("fixture", token)
                    assertArrayEquals(byteArrayOf(1, 2), photo)
                    failure?.let { throw it }
                    MissionHttpResponse(status, text, retry)
                }
            ).interpret(id, "shop-taxonomy-v1", byteArrayOf(1, 2), "fixture")
        }

    private fun success(text: String) = (interpret(text = text) as InterpretResult.Success).interpretation

    @Test
    fun exhaustedCreditsKeepServerBalanceForSameRequestRetry() {
        val result = interpret(402, """{"error":{"code":"CREDITS_EXHAUSTED","retryable":true},"balance":{"dailyFreeRemaining":0,"dailyFreeLimit":3,"rewardCredits":0,"resetsAt":"2026-10-28T15:00:00.000Z","adsMode":"off"}}""") as InterpretResult.Error
        assertEquals(MissionError.CREDITS_EXHAUSTED, result.code)
        assertTrue(result.retryable)
        assertEquals(0, result.balance!!.total)
        assertFalse(result.balance!!.demoAdsEnabled)
    }

    @Test
    fun specificGeneralUnsupportedAndInsufficientAreDistinct() {
        assertEquals(DescriptionLevel.SPECIFIC, success(body()).level)
        val general = success(body(description = "RESTAURANT_GENERAL", level = "GENERAL"))
        assertEquals(DescriptionLevel.GENERAL to "RESTAURANT", general.level to general.categoryId)
        val unsupported = success(body("UNSUPPORTED", null, null, null))
        assertEquals(InterpretStatus.UNSUPPORTED to null, unsupported.status to unsupported.categoryId)
        assertEquals(InterpretStatus.INSUFFICIENT, success(body("INSUFFICIENT", null, null, null)).status)
    }

    @Test
    fun inconsistentAnswersAreErrorsNotResults() {
        for (bad in listOf(
            body(request = "00000000-1234-4234-8234-123456789abc"),
            body(version = "shop-taxonomy-v0"),
            body(category = null),
            body("UNSUPPORTED", "CAFE", null, null),
            body(level = "MAYBE"),
            body(status = "GUESS"),
            "not json",
        )) assertEquals(bad, InterpretResult.Error(MissionError.INVALID_RESPONSE), interpret(text = bad))
    }

    @Test
    fun serverErrorsKeepTheirMeaning() {
        fun error(code: String, retryable: Boolean = false, status: Int = 503) =
            interpret(status, """{"error":{"code":"$code","retryable":$retryable}}""", "7")
        assertEquals(InterpretResult.Error(MissionError.RATE_LIMITED, true, 7), error("RATE_LIMITED", true, 429))
        assertEquals(MissionError.ACCESS_EXPIRED, (error("ACCESS_EXPIRED", status = 401) as InterpretResult.Error).code)
        assertEquals(MissionError.VERSION_MISMATCH, (error("TAXONOMY_VERSION_MISMATCH", status = 409) as InterpretResult.Error).code)
        assertEquals(MissionError.BUDGET_EXHAUSTED, (error("BUDGET_EXHAUSTED") as InterpretResult.Error).code)
        assertEquals(MissionError.INVALID_RESPONSE, (error("INVALID_UPSTREAM_RESPONSE", status = 502) as InterpretResult.Error).code)
        assertEquals(MissionError.UNRECOVERABLE, (error("RESULT_UNRECOVERABLE", status = 409) as InterpretResult.Error).code)
    }

    @Test
    fun networkFailuresAreRetryableErrors() {
        assertEquals(InterpretResult.Error(MissionError.OFFLINE, true), interpret(failure = UnknownHostException()))
        assertEquals(InterpretResult.Error(MissionError.TIMEOUT, true), interpret(failure = SocketTimeoutException()))
    }
}
