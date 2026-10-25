package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.LocalDateKey
import java.time.Instant
import java.time.ZoneOffset

/** The device's local calendar date of an instant (STK-07). Replaced in tests to fix the time zone. */
fun interface LocalDateProvider {
    fun dateOf(epochMs: Long): LocalDateKey

    companion object {
        /** Test default only; the app binds the device time zone. */
        val UTC = LocalDateProvider { ms -> LocalDateKey.of(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) }
    }
}
