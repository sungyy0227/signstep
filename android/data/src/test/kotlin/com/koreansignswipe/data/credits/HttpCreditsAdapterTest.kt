package com.koreansignswipe.data.credits

import com.koreansignswipe.data.mission.MissionHttpResponse
import com.koreansignswipe.domain.model.*
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HttpCreditsAdapterTest {
    private val json = """{"dailyFreeRemaining":2,"dailyFreeLimit":3,"rewardCredits":4,"resetsAt":"2026-10-28T15:00:00.000Z","adsMode":"demo"}"""

    @Test
    fun balancePreservesServerResetAndRecordsCheckTime() = runBlocking {
        val adapter = HttpCreditsAdapter(CreditsHttpTransport { path, body, token ->
            assertEquals("/v1/credits", path)
            assertNull(body)
            assertEquals("fixture", token)
            MissionHttpResponse(200, json)
        }, now = { 123L })
        val balance = (adapter.balance("fixture") as CreditsResult.Success).balance
        assertEquals(CreditBalance(2, 3, 4, 1793199600000L, "demo", 123L), balance)
        assertEquals(6, balance.total)
        assertTrue(balance.demoAdsEnabled)
    }

    @Test
    fun invalidBalanceNeverBecomesFreeScans() = runBlocking {
        for (body in listOf("{}", json.replace(":2", ":-1"), json.replace(":2", ":4"),
            json.replace(":4", ":-1"), json.replace(":2", ":2.5"),
            json.replace("2026-10-28T15:00:00.000Z", "tomorrow"))) {
            val adapter = HttpCreditsAdapter(CreditsHttpTransport { _, _, _ -> MissionHttpResponse(200, body) })
            assertEquals(body, CreditsResult.Error(MissionError.INVALID_RESPONSE), adapter.balance("fixture"))
        }
    }

    @Test
    fun errorsAndCancellationKeepTheirMeaning() = runBlocking {
        for ((failure, expected) in listOf(UnknownHostException() to MissionError.OFFLINE,
            SocketTimeoutException() to MissionError.TIMEOUT)) {
            val adapter = HttpCreditsAdapter(CreditsHttpTransport { _, _, _ -> throw failure })
            assertEquals(CreditsResult.Error(expected, true), adapter.balance("fixture"))
        }
        val denied = HttpCreditsAdapter(CreditsHttpTransport { _, _, _ ->
            MissionHttpResponse(400, """{"error":{"code":"INSTALLATION_REQUIRED","retryable":false}}""")
        })
        assertEquals(CreditsResult.Error(MissionError.INSTALLATION_REQUIRED), denied.balance("fixture"))
        try {
            HttpCreditsAdapter(CreditsHttpTransport { _, _, _ -> throw CancellationException() }).balance("fixture")
            fail("Cancellation must propagate")
        } catch (_: CancellationException) { }
    }
}
