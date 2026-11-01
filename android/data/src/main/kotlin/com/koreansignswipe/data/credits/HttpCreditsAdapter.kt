package com.koreansignswipe.data.credits

import com.koreansignswipe.data.mission.MissionHttpResponse
import com.koreansignswipe.domain.model.CreditsResult
import com.koreansignswipe.domain.model.MissionError
import com.koreansignswipe.domain.port.CreditsPort
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.DateTimeException
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import org.json.JSONObject

fun interface CreditsHttpTransport {
    /** A null body is GET; a non-null body is a JSON POST. */
    suspend fun request(path: String, body: String?, token: String): MissionHttpResponse
}

class HttpCreditsAdapter(
    private val transport: CreditsHttpTransport,
    private val now: () -> Long = System::currentTimeMillis,
) : CreditsPort {
    override suspend fun balance(token: String): CreditsResult = try {
        val response = transport.request("/v1/credits", null, token)
        val json = JSONObject(response.body)
        if (response.status == 200) CreditsResult.Success(json.creditBalance(now()))
        else {
            val error = json.getJSONObject("error")
            CreditsResult.Error(creditError(error.getString("code")), error.getBoolean("retryable"))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: SocketTimeoutException) {
        CreditsResult.Error(MissionError.TIMEOUT, true)
    } catch (_: IOException) {
        CreditsResult.Error(MissionError.OFFLINE, true)
    } catch (_: JSONException) {
        CreditsResult.Error(MissionError.INVALID_RESPONSE)
    } catch (_: IllegalArgumentException) {
        CreditsResult.Error(MissionError.INVALID_RESPONSE)
    } catch (_: DateTimeException) {
        CreditsResult.Error(MissionError.INVALID_RESPONSE)
    }
}
