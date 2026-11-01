package com.koreansignswipe.data.mission

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class WorkerHttpTransportTest {
    private val id = "12345678-1234-4234-8234-123456789abc"
    private class Connection : HttpURLConnection(URL("https://fixture.invalid")) {
        val writes = AtomicInteger()

        override fun connect() {}

        override fun disconnect() {}

        override fun usingProxy() = false

        override fun getOutputStream() = ByteArrayOutputStream().also { writes.incrementAndGet() }

        override fun getInputStream() = ByteArrayInputStream("{}".toByteArray())

        override fun getResponseCode() = 200
    }

    @Test
    fun aiUploadIncludesPersistentInstallationHeader() = runBlocking {
        val connection = Connection()
        WorkerHttpTransport(connectionFactory = { connection }, installationId = { id })
            .post(emptyMap(), byteArrayOf(1), "fixture")
        assertEquals(id, connection.getRequestProperty("X-Installation-Id"))
        assertEquals("Bearer fixture", connection.getRequestProperty("Authorization"))
    }

    @Test
    fun canceledQueuedRequestNeverOpensOutputStream() = runBlocking {
        val executor = Executors.newSingleThreadExecutor()
        val latch = CountDownLatch(1)
        executor.submit { latch.await() }
        try {
            val connection = Connection()
            val transport = WorkerHttpTransport({ connection }, executor, installationId = { id })
            val job =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    transport.post(emptyMap(), byteArrayOf(), "fixture")
                }
            job.cancelAndJoin()
            latch.countDown()
            executor.submit {}.get(2, TimeUnit.SECONDS)
            assertEquals(0, connection.writes.get())
        } finally {
            latch.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun expiredQueuedRequestNeverOpensOutputStream() = runBlocking {
        val executor = Executors.newSingleThreadExecutor()
        val latch = CountDownLatch(1)
        executor.submit { latch.await() }
        try {
            val connection = Connection()
            val transport = WorkerHttpTransport({ connection }, executor, 20, installationId = { id })
            assertTrue(
                runCatching { transport.post(emptyMap(), byteArrayOf(), "fixture") }
                    .exceptionOrNull() is java.net.SocketTimeoutException
            )
            latch.countDown()
            executor.submit {}.get(2, TimeUnit.SECONDS)
            assertEquals(0, connection.writes.get())
        } finally {
            latch.countDown()
            executor.shutdownNow()
        }
    }
}
