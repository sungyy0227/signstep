package com.koreansignswipe.data.credits

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WorkerCreditsHttpTransportTest {
    private class Connection : HttpURLConnection(URL("https://fixture.invalid")) {
        val output = ByteArrayOutputStream()
        var writes = 0
        override fun connect() { }
        override fun disconnect() { }
        override fun usingProxy() = false
        override fun getOutputStream() = output.also { writes++ }
        override fun getInputStream() = ByteArrayInputStream("{}".toByteArray())
        override fun getResponseCode() = 200
    }

    @Test
    fun balanceIsGetWithInstallationIdAndNoBody() = runBlocking {
        val connection = Connection()
        var requested = ""
        val transport = WorkerCreditsHttpTransport(installationId = { "12345678-1234-4234-8234-123456789abc" }, connectionFactory = { path ->
            requested = path
            connection
        })
        transport.request("/v1/credits", null, "fixture")
        assertEquals("/v1/credits", requested)
        assertEquals("GET", connection.requestMethod)
        assertEquals(0, connection.writes)
        assertEquals("12345678-1234-4234-8234-123456789abc", connection.getRequestProperty("X-Installation-Id"))
        assertEquals("Bearer fixture", connection.getRequestProperty("Authorization"))
        assertFalse(connection.instanceFollowRedirects)
    }

    @Test
    fun demoCompletionIsJsonPostWithSameInstallationId() = runBlocking {
        val connection = Connection()
        WorkerCreditsHttpTransport(installationId = { "12345678-1234-4234-8234-123456789abc" }, connectionFactory = { connection })
            .request("/v1/credits/ads/complete", "{\"grantId\":\"fixture\"}", "fixture")
        assertEquals("POST", connection.requestMethod)
        assertEquals("application/json", connection.getRequestProperty("Content-Type"))
        assertEquals("{\"grantId\":\"fixture\"}", connection.output.toString("UTF-8"))
        assertEquals("12345678-1234-4234-8234-123456789abc", connection.getRequestProperty("X-Installation-Id"))
    }
}
