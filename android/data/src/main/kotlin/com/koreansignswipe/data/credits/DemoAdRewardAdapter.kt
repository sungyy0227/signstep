package com.koreansignswipe.data.credits

import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.AdRewardPort
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import org.json.JSONObject

/** Only the server may grant a reward. Starting or closing a demo ad cannot credit anything. */
class DemoAdRewardAdapter(private val transport: CreditsHttpTransport) : AdRewardPort {
    override suspend fun start(token: String): AdRewardResult = request("start", "{}", token) { json ->
        val grantId = json.getString("grantId")
        require(UUID.fromString(grantId).version() == 4)
        require(json.getBoolean("demo"))
        val seconds = json.exactInt("minWatchSeconds")
        require(seconds >= 0) // 0 since 2026-11-09: the presentation demo grants at once
        AdRewardResult.Started(DemoAdGrant(grantId, seconds))
    }

    override suspend fun complete(grantId: String, token: String): AdRewardResult =
        request("complete", JSONObject().put("grantId", grantId).toString(), token) { json ->
            require(json.getString("grantId") == grantId && json.getBoolean("demo"))
            val reward = json.exactInt("reward")
            require(reward == 1)
            AdRewardResult.Completed(grantId, reward)
        }

    private suspend fun request(
        action: String,
        body: String,
        token: String,
        parse: (JSONObject) -> AdRewardResult,
    ): AdRewardResult = try {
        val response = transport.request("/v1/credits/ads/$action", body, token)
        val json = JSONObject(response.body)
        if (response.status == 200) parse(json)
        else {
            val error = json.getJSONObject("error")
            AdRewardResult.Error(creditError(error.getString("code")), error.getBoolean("retryable"))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: SocketTimeoutException) {
        AdRewardResult.Error(MissionError.TIMEOUT, true)
    } catch (_: IOException) {
        AdRewardResult.Error(MissionError.OFFLINE, true)
    } catch (_: JSONException) {
        AdRewardResult.Error(MissionError.INVALID_RESPONSE)
    } catch (_: IllegalArgumentException) {
        AdRewardResult.Error(MissionError.INVALID_RESPONSE)
    }
}
