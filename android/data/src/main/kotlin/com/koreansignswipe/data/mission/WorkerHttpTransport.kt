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
) : MissionHttpTransport {
    override suspend fun post(
        fields: Map<String, String>,
        photo: ByteArray,
        token: String,
    ): MissionHttpResponse = suspendCancellableCoroutine { continuation ->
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
        requests.execute {
            try {
                if (finished.get() || !continuation.isActive) return@execute
                val boundary = "sign-${UUID.randomUUID()}"
                val body =
                    ByteArrayOutputStream()
                        .apply {
                            fields.forEach { (name, value) ->
                                write(
                                    "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n"
                                        .toByteArray()
                                )
                            }
                            write(
                                "--$boundary\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"photo.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n"
                                    .toByteArray()
                            )
                            write(photo)
                            write("\r\n--$boundary--\r\n".toByteArray())
                        }
                        .toByteArray()
                connection.requestMethod = "POST"
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 10000
                connection.readTimeout = 25000
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("User-Agent", "KoreanSignSwipe/0.1 Android")
                connection.setRequestProperty(
                    "Content-Type",
                    "multipart/form-data; boundary=$boundary",
                )
                connection.setFixedLengthStreamingMode(body.size)
                if (finished.get() || !continuation.isActive) return@execute
                connection.outputStream.use { it.write(body) }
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

    companion object {
        private val executor = Executors.newFixedThreadPool(2)
        private val timer = Executors.newSingleThreadScheduledExecutor()
    }
}
