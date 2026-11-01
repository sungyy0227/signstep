package com.koreansignswipe.data.mission

import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.MissionJudgePort
import com.koreansignswipe.data.credits.creditBalance
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

data class MissionHttpResponse(val status: Int, val body: String, val retryAfter: String? = null)

fun interface MissionHttpTransport {
    suspend fun post(
        fields: Map<String, String>,
        photo: ByteArray,
        token: String,
    ): MissionHttpResponse
}

class HttpMissionJudgeAdapter(private val transport: MissionHttpTransport) : MissionJudgePort {
    override suspend fun evaluate(
        missionId: String,
        missionVersion: String,
        attemptId: String,
        photo: ByteArray,
        token: String,
    ): MissionEvaluationResult {
        return try {
            val response =
                transport.post(
                    mapOf(
                        "missionId" to missionId,
                        "missionVersion" to missionVersion,
                        "attemptId" to attemptId,
                    ),
                    photo,
                    token,
                )
            val body = JSONObject(response.body)
            if (response.status == 200) {
                val verdict = MissionVerdict.valueOf(body.getString("verdict"))
                val reason = MissionReason.valueOf(body.getString("reasonCode"))
                require(
                    body.getString("attemptId") == attemptId &&
                        body.getString("missionId") == missionId
                )
                require(
                    body.getString("modelVersion") == "jev-1.14.0" &&
                        body.getString("policyVersion") == "field-v1-draft"
                )
                require(
                    when (verdict) {
                        MissionVerdict.MATCH -> reason == MissionReason.MATCHED
                        MissionVerdict.NO_MATCH -> reason == MissionReason.NOT_MATCHED
                        MissionVerdict.INSUFFICIENT ->
                            reason in
                                setOf(
                                    MissionReason.LOW_CONFIDENCE,
                                    MissionReason.NOT_ENOUGH_EVIDENCE,
                                )
                    }
                )
                MissionEvaluationResult.Success(
                    MissionEvaluation(
                        attemptId,
                        missionId,
                        verdict,
                        reason,
                        body.getString("policyVersion"),
                        body.getString("modelVersion"),
                    )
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
                        "MISSION_VERSION_MISMATCH",
                        "UNKNOWN_MISSION" -> MissionError.VERSION_MISMATCH
                        "RESULT_UNRECOVERABLE",
                        "IDEMPOTENCY_CONFLICT" -> MissionError.UNRECOVERABLE
                        "IMAGE_TOO_LARGE",
                        "UNSUPPORTED_IMAGE",
                        "INVALID_IMAGE_DIMENSIONS",
                        "INVALID_REQUEST" -> MissionError.INVALID_PHOTO
                        "INVALID_UPSTREAM_RESPONSE" -> MissionError.INVALID_RESPONSE
                        "SERVICE_UNAVAILABLE",
                        "UPSTREAM_ERROR" -> MissionError.SERVICE_UNAVAILABLE
                        else -> MissionError.INVALID_RESPONSE
                    }
                MissionEvaluationResult.Error(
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
            MissionEvaluationResult.Error(MissionError.TIMEOUT, true)
        } catch (e: IOException) {
            MissionEvaluationResult.Error(MissionError.OFFLINE, true)
        } catch (e: IllegalArgumentException) {
            MissionEvaluationResult.Error(MissionError.INVALID_RESPONSE)
        } catch (e: org.json.JSONException) {
            MissionEvaluationResult.Error(MissionError.INVALID_RESPONSE)
        } catch (e: java.time.DateTimeException) {
            MissionEvaluationResult.Error(MissionError.INVALID_RESPONSE)
        }
    }
}
