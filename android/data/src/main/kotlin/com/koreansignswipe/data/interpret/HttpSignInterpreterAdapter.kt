package com.koreansignswipe.data.interpret

import com.koreansignswipe.data.mission.MissionHttpTransport
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.SignInterpreterPort
import com.koreansignswipe.data.credits.creditBalance
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/**
 * Sends one photo to the Worker's sign interpreter in one language. A malformed or inconsistent answer (another
 * request, language or version, text that breaks the server's own limits) is an error, never a result.
 */
class HttpSignInterpreterAdapter(private val transport: MissionHttpTransport) : SignInterpreterPort {
    override suspend fun interpret(
        requestId: String,
        language: String,
        photo: ByteArray,
        token: String,
    ): InterpretResult =
        try {
            val version = SignInterpreterContract.VERSION
            val response =
                transport.post(mapOf("interpretVersion" to version, "language" to language, "requestId" to requestId), photo, token)
            val body = JSONObject(response.body)
            if (response.status == 200) {
                require(body.getString("requestId") == requestId)
                require(body.getString("language") == language)
                require(body.getString("interpretVersion") == version)
                require(body.getString("modelVersion").isNotBlank())
                InterpretResult.Success(signInterpretation(body))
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
                        "INTERPRET_VERSION_MISMATCH" -> MissionError.VERSION_MISMATCH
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

/** Reads a Worker or stored answer with the server's own limits; anything outside them throws. */
fun signInterpretation(body: JSONObject): SignInterpretation {
    val status = SignReadStatus.valueOf(body.getString("status"))
    fun text(name: String, max: Int, from: JSONObject = body) =
        from.getString(name).also { require(it.codePointCount(0, it.length) <= max && it == it.trim()) }
    val terms = body.getJSONArray("terms").let { array ->
        (0 until array.length()).map { i ->
            val t = array.getJSONObject(i)
            SignTerm(text("korean", 40, t).also { require(it.isNotEmpty()) }, text("explanation", 240, t).also { require(it.isNotEmpty()) }, t.getBoolean("isName"))
        }
    }
    val result = SignInterpretation(
        body.getString("requestId"), status, text("koreanText", 80), text("meaning", 300), terms, text("context", 300),
        body.getString("language"), body.getString("interpretVersion"), body.getString("modelVersion"),
    )
    require(result.language in SignInterpreterContract.LANGUAGES)
    if (status == SignReadStatus.READ)
        require(result.koreanText.isNotEmpty() && HANGUL.containsMatchIn(result.koreanText) && result.meaning.isNotEmpty() && terms.size in 1..6)
    else require(result.koreanText.isEmpty() && result.meaning.isEmpty() && terms.isEmpty() && result.context.isEmpty())
    return result
}

private val HANGUL = Regex("[\u1100-\u11ff\u3130-\u318f\uac00-\ud7a3]")
