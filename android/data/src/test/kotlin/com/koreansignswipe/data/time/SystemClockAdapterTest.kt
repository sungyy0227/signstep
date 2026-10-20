package com.koreansignswipe.data.time

import java.time.Instant
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemClockAdapterTest {
    @Test fun returnsEpochMillisecondsInsteadOfSecondsOrUptime() {
        val before = Instant.now().toEpochMilli()
        val actual = SystemClockAdapter().nowMs()
        val after = Instant.now().toEpochMilli()
        assertTrue("$actual must be epoch milliseconds in [$before, $after]", actual in before..after)
    }
}
