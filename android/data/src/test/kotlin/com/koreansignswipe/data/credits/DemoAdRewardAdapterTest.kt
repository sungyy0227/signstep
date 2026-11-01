package com.koreansignswipe.data.credits

import com.koreansignswipe.data.mission.MissionHttpResponse
import com.koreansignswipe.domain.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DemoAdRewardAdapterTest {
    private val grant = "12345678-1234-4234-8234-123456789abc"

    @Test
    fun startDoesNotCompleteOrGrantLocally() = runBlocking {
        val calls = mutableListOf<String>()
        val adapter = DemoAdRewardAdapter(CreditsHttpTransport { path, body, token ->
            calls += path
            assertEquals("fixture", token)
            assertEquals("{}", body)
            MissionHttpResponse(200, """{"grantId":"$grant","minWatchSeconds":5,"demo":true}""")
        })
        assertEquals(AdRewardResult.Started(DemoAdGrant(grant, 5)), adapter.start("fixture"))
        assertEquals(listOf("/v1/credits/ads/start"), calls)
    }

    @Test
    fun completeUsesSameGrantAndOnlyAcceptsServerReward() = runBlocking {
        val adapter = DemoAdRewardAdapter(CreditsHttpTransport { path, body, _ ->
            assertEquals("/v1/credits/ads/complete", path)
            assertEquals(grant, JSONObject(body!!).getString("grantId"))
            MissionHttpResponse(200, """{"grantId":"$grant","reward":1,"demo":true}""")
        })
        assertEquals(AdRewardResult.Completed(grant, 1), adapter.complete(grant, "fixture"))
    }

    @Test
    fun earlyUnavailableAndMalformedGrantNeverGrantReward() = runBlocking {
        for ((status, body, expected) in listOf(
            Triple(409, """{"error":{"code":"AD_NOT_FINISHED","retryable":true}}""", AdRewardResult.Error(MissionError.AD_NOT_FINISHED, true)),
            Triple(404, """{"error":{"code":"NOT_FOUND","retryable":false}}""", AdRewardResult.Error(MissionError.ADS_UNAVAILABLE)),
            Triple(200, """{"grantId":"$grant","reward":1,"demo":false}""", AdRewardResult.Error(MissionError.INVALID_RESPONSE)),
            Triple(200, """{"grantId":"other","reward":1,"demo":true}""", AdRewardResult.Error(MissionError.INVALID_RESPONSE)),
        )) {
            val adapter = DemoAdRewardAdapter(CreditsHttpTransport { _, _, _ -> MissionHttpResponse(status, body) })
            assertEquals(expected, adapter.complete(grant, "fixture"))
        }
    }
}
