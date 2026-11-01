package com.koreansignswipe.data.interpret

import com.koreansignswipe.data.mission.MissionHttpTransport
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.SignInterpreterPort
import com.koreansignswipe.data.credits.creditBalance
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/** Sends one photo to the Worker's interpreter. A malformed or inconsistent answer is an error, never a result. */
class HttpSignInterpreterAdapter(private val transport: MissionHttpTransport) : SignInterpreterPort {
    override suspend fun interpret(
        requestId: String,
        taxonomyVersion: String,
        photo: ByteArray,
        token: String,
    ): InterpretResult =
        try {
            val response =
                transport.post(mapOf("taxonomyVersion" to taxonomyVersion, "requestId" to requestId), photo, token)
            val body = JSONObject(response.body)
            if (response.status == 200) {
                val status = InterpretStatus.valueOf(body.getString("status"))
                fun id(name: String) = if (body.isNull(name)) null else body.getString(name)
                val category = id("categoryId")
                val description = id("descriptionId")
                val level = id("descriptionLevel")?.let(DescriptionLevel::valueOf)
                require(body.getString("requestId") == requestId)
                require(body.getString("taxonomyVersion") == taxonomyVersion)
                require(body.getString("modelVersion").isNotBlank())
                require(
                    if (status == InterpretStatus.IDENTIFIED) category != null && description != null && level != null
                    else category == null && description == null && level == null
                )
                InterpretResult.Success(
                    ShopInterpretation(requestId, status, category, description, level, taxonomyVersion, body.getString("modelVersion"))
                )
            } else {
                val error = body.getJSONObject("error")
                val code =
                    when (error.getString("code")) {
                        "ACCESS_REQUIRED" -> MissionError.ACCESS_REQUIRED
                        "ACCESS_EXPIRED" -> MissionError.ACCESS_EXPIRED
                        "RATE_LIMITED" -> MissionError.RATE_LIMITED
                        "IN_PROGRESS" -> MissionError.IN_PROGRESS
                        "UPSTREAM_TIMEOUT" -> MissionError.TIMEOUT
                        "BUDGET_EXHAUSTED" -> MissionError.BUDGET_EXHAUSTED
                        "CREDITS_EXHAUSTED" -> MissionError.CREDITS_EXHAUSTED
                        "INSTALLATION_REQUIRED" -> MissionError.INSTALLATION_REQUIRED
                        "TAXONOMY_VERSION_MISMATCH" -> MissionError.VERSION_MISMATCH
                        "RESULT_UNRECOVERABLE",
                        "IDEMPOTENCY_CONFLICT" -> MissionError.UNRECOVERABLE
                        "IMAGE_TOO_LARGE",
                        "UNSUPPORTED_IMAGE",
                        "INVALID_IMAGE_DIMENSIONS",
                        "INVALID_REQUEST" -> MissionError.INVALID_PHOTO
                        "SERVICE_UNAVAILABLE",
                        "UPSTREAM_ERROR" -> MissionError.SERVICE_UNAVAILABLE
                        else -> MissionError.INVALID_RESPONSE
                    }
                InterpretResult.Error(
                    code,
                    error.getBoolean("retryable"),
                    response.retryAfter?.toLongOrNull()?.coerceIn(0, 86400)?.toInt() ?: 0,
                    if (code == MissionError.CREDITS_EXHAUSTED) {
                        require(response.status == 402)
                        body.getJSONObject("balance").creditBalance(System.currentTimeMillis())
                    } else null,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocketTimeoutException) {
            InterpretResult.Error(MissionError.TIMEOUT, true)
        } catch (e: IOException) {
            InterpretResult.Error(MissionError.OFFLINE, true)
        } catch (e: IllegalArgumentException) {
            InterpretResult.Error(MissionError.INVALID_RESPONSE)
        } catch (e: org.json.JSONException) {
            InterpretResult.Error(MissionError.INVALID_RESPONSE)
        } catch (e: java.time.DateTimeException) {
            InterpretResult.Error(MissionError.INVALID_RESPONSE)
        }
}
