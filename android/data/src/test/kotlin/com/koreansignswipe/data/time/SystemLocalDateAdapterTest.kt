package com.koreansignswipe.data.time

import com.koreansignswipe.domain.model.LocalDateKey
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemLocalDateAdapterTest {
    private fun at(zone: String, y: Int, m: Int, d: Int, h: Int, min: Int) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, ZoneId.of(zone)).toInstant().toEpochMilli()

    @Test fun localMidnightSplitsDays() { // STK-07
        val seoul = SystemLocalDateAdapter { ZoneId.of("Asia/Seoul") }
        assertEquals(LocalDateKey("2026-10-24"), seoul.dateOf(at("Asia/Seoul", 2026, 10, 24, 23, 59)))
        assertEquals(LocalDateKey("2026-10-25"), seoul.dateOf(at("Asia/Seoul", 2026, 10, 25, 0, 1)))
    }

    @Test fun theZoneAtTheMomentOfTheChoiceDecides() { // STK-07: a later zone change does not move saved days
        var zone = ZoneId.of("Asia/Seoul")
        val adapter = SystemLocalDateAdapter { zone }
        val instant = at("UTC", 2026, 10, 24, 16, 30) // 01:30 on the 25th in Seoul
        val saved = adapter.dateOf(instant)
        zone = ZoneId.of("America/Los_Angeles")
        assertEquals(LocalDateKey("2026-10-25"), saved)
        assertEquals("the same instant is the 24th in Los Angeles", LocalDateKey("2026-10-24"), adapter.dateOf(instant))
    }
}
