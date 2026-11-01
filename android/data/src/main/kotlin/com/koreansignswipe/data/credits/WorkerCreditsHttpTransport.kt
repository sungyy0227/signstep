package com.koreansignswipe.data.credits

import com.koreansignswipe.data.mission.MissionHttpResponse
import com.koreansignswipe.data.mission.WorkerHttpTransport
import java.net.HttpURLConnection
import java.net.URL

class WorkerCreditsHttpTransport(
    private val installationId: suspend () -> String,
    private val connectionFactory: (String) -> HttpURLConnection = { path ->
        URL("https://korean-sign-study.vanilla-flappy-bird.workers.dev$path")
            .openConnection() as HttpURLConnection
    },
) : CreditsHttpTransport {
    override suspend fun request(path: String, body: String?, token: String): MissionHttpResponse {
        require(path in setOf("/v1/credits", "/v1/credits/ads/start", "/v1/credits/ads/complete"))
        return WorkerHttpTransport(
            connectionFactory = { connectionFactory(path) },
            installationId = installationId,
        ).json(body, token)
    }
}
