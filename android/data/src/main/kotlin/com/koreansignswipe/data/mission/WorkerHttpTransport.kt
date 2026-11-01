package com.koreansignswipe.data.mission

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Fixed HTTPS origin. No redirects, request logging or embedded credentials. Cancellation closes
 * the socket.
 */
class WorkerHttpTransport(
    private val connectionFactory: () -> HttpURLConnection = {
        URL("https://korean-sign-study.vanilla-flappy-bird.workers.dev/v1/missions/evaluate")
            .openConnection() as HttpURLConnection
    },
    private val requests: java.util.concurrent.ExecutorService = executor,
    private val deadlineMs: Long = 25000,
    private val installationId: suspend () -> String,
) : MissionHttpTransport {
    override suspend fun post(
        fields: Map<String, String>,
        photo: ByteArray,
        token: String,
    ): MissionHttpResponse = execute("POST", token) {
        val boundary = "sign-${UUID.randomUUID()}"
        "multipart/form-data; boundary=$boundary" to ByteArrayOutputStream().apply {
            fields.forEach { (name, value) ->
                write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
            }
            write("--$boundary\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"photo.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".toByteArray())
            write(photo)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
    }

    /** JSON endpoints share the same origin restrictions, cancellation, deadline and size limit. */
    suspend fun json(body: String?, token: String): MissionHttpResponse =
        execute(if (body == null) "GET" else "POST", token) {
            body?.let { "application/json" to it.toByteArray(Charsets.UTF_8) }
        }

    private suspend fun execute(
        method: String,
        token: String,
        content: () -> Pair<String, ByteArray>?,
    ): MissionHttpResponse {
        val id = installationId()
        return suspendCancellableCoroutine { continuation ->
            val connection = connectionFactory()
            val finished = AtomicBoolean(false)
            val deadline =
                timer.schedule(
                    {
                        if (finished.compareAndSet(false, true)) {
                            connection.disconnect()
                            continuation.resumeWith(Result.failure(SocketTimeoutException()))
                        }
                    },
                    deadlineMs,
                    TimeUnit.MILLISECONDS,
                )
            continuation.invokeOnCancellation {
                finished.set(true)
                deadline.cancel(false)
                connection.disconnect()
            }
            requests.execute io@{
                try {
                    if (finished.get() || !continuation.isActive) return@io
                    val payload = content()
                    connection.requestMethod = method
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 10000
                    connection.readTimeout = 25000
                    connection.doOutput = payload != null
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("X-Installation-Id", id)
                    connection.setRequestProperty("User-Agent", "KoreanSignSwipe/0.1 Android")
                    if (payload != null) {
                        connection.setRequestProperty("Content-Type", payload.first)
                        connection.setFixedLengthStreamingMode(payload.second.size)
                    }
                    if (finished.get() || !continuation.isActive) return@io
                    if (payload != null) connection.outputStream.use { it.write(payload.second) }
                    val status = connection.responseCode
                    val stream =
                        if (status in 200..299) connection.inputStream else connection.errorStream
                    val response =
                        stream
                            ?.use { input ->
                                val output = ByteArrayOutputStream()
                                val buffer = ByteArray(4096)
                                while (true) {
                                    val size = input.read(buffer)
                                    if (size < 0) break
                                    if (output.size() + size > 65536)
                                        throw IOException("Response too large")
                                    output.write(buffer, 0, size)
                                }
                                output.toString("UTF-8")
                            }
                            .orEmpty()
                    if (finished.compareAndSet(false, true))
                        continuation.resumeWith(
                            Result.success(
                                MissionHttpResponse(
                                    status,
                                    response,
                                    connection.getHeaderField("Retry-After"),
                                )
                            )
                        )
                } catch (e: Exception) {
                    if (finished.compareAndSet(false, true))
                        continuation.resumeWith(Result.failure(e))
                } finally {
                    deadline.cancel(false)
                    connection.disconnect()
                }
            }
        }
    }

    companion object {
        private val executor = Executors.newFixedThreadPool(2)
        private val timer = Executors.newSingleThreadScheduledExecutor()
    }
}
