package com.koreansignswipe.data.interpret

import com.koreansignswipe.data.mission.MissionHttpResponse
import com.koreansignswipe.data.mission.MissionHttpTransport
import com.koreansignswipe.domain.model.*
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** FR-52/53, IN-11/12: server answers become results or errors; nothing is substituted. */
class HttpSignInterpreterAdapterTest {
    private val id = "12345678-1234-4234-8234-123456789abc"
    private val terms = """[{"korean":"본","explanation":"Part of the brand name Bonjuk.","isName":true},{"korean":"죽","explanation":"Rice porridge.","isName":false}]"""

    private fun body(
        status: String = "READ",
        korean: String = "본죽",
        meaning: String = "Bonjuk, a Korean rice porridge restaurant.",
        termsJson: String = terms,
        context: String = "A small restaurant.",
        request: String = id,
        language: String = "ja",
        version: String = "sign-meaning-v1",
    ) = JSONObject().put("requestId", request).put("status", status).put("koreanText", korean).put("meaning", meaning)
        .put("terms", JSONArray(termsJson)).put("context", context).put("language", language)
        .put("interpretVersion", version).put("modelVersion", "gpt-6.1-terra").toString()

    private fun notRead(status: String) = body(status, "", "", "[]", "")

    private fun interpret(status: Int = 200, text: String = body(), retry: String? = null, failure: Exception? = null) =
        runBlocking {
            HttpSignInterpreterAdapter(
                MissionHttpTransport { fields, photo, token ->
                    assertEquals(mapOf("interpretVersion" to "sign-meaning-v1", "language" to "ja", "requestId" to id), fields)
                    assertEquals("fixture", token)
                    assertArrayEquals(byteArrayOf(1, 2), photo)
                    failure?.let { throw it }
                    MissionHttpResponse(status, text, retry)
                }
            ).interpret(id, "ja", byteArrayOf(1, 2), "fixture")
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
    fun aReadSignKeepsItsTextTermsAndLanguage() {
        assertEquals(
            SignInterpretation(
                id, SignReadStatus.READ, "본죽", "Bonjuk, a Korean rice porridge restaurant.",
                listOf(SignTerm("본", "Part of the brand name Bonjuk.", true), SignTerm("죽", "Rice porridge.", false)),
                "A small restaurant.", "ja", "sign-meaning-v1", "gpt-6.1-terra",
            ),
            success(body()),
        )
        assertEquals("", success(body(context = "")).context)
    }

    @Test
    fun unreadableAndNoKoreanAreDistinctAndEmpty() {
        assertEquals(SignReadStatus.UNREADABLE, success(notRead("UNREADABLE")).status)
        val none = success(notRead("NO_KOREAN"))
        assertEquals(SignReadStatus.NO_KOREAN to emptyList<SignTerm>(), none.status to none.terms)
    }

    @Test
    fun inconsistentAnswersAreErrorsNotResults() {
        val term = """{"korean":"죽","explanation":"Porridge.","isName":false}"""
        for (bad in listOf(
            body(request = "00000000-1234-4234-8234-123456789abc"),
            body(language = "en"),
            body(version = "sign-meaning-v0"),
            body(status = "IDENTIFIED"),
            body(korean = "CU"),
            body(korean = ""),
            body(meaning = ""),
            body(meaning = "a".repeat(301)),
            body(termsJson = "[]"),
            body(termsJson = "[" + List(7) { term }.joinToString(",") + "]"),
            body(termsJson = """[{"korean":"","explanation":"x","isName":false}]"""),
            body(termsJson = """[{"korean":"죽","explanation":"x"}]"""),
            body(context = " padded "),
            body("UNREADABLE"),
            body("NO_KOREAN", "", "", "[]", "Some context"),
            "not json",
        )) assertEquals(bad, InterpretResult.Error(MissionError.INVALID_RESPONSE), interpret(text = bad))
    }

    @Test
    fun serverErrorsKeepTheirMeaning() {
        fun error(code: String, retryable: Boolean = false, status: Int = 503) =
            interpret(status, """{"error":{"code":"$code","retryable":$retryable}}""", "7")
        assertEquals(InterpretResult.Error(MissionError.RATE_LIMITED, true, 7), error("RATE_LIMITED", true, 429))
        assertEquals(MissionError.ACCESS_EXPIRED, (error("ACCESS_EXPIRED", status = 401) as InterpretResult.Error).code)
        assertEquals(MissionError.VERSION_MISMATCH, (error("INTERPRET_VERSION_MISMATCH", status = 409) as InterpretResult.Error).code)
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
