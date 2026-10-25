package com.koreansignswipe.data.time

import com.koreansignswipe.domain.model.LocalDateKey
import com.koreansignswipe.domain.port.LocalDateProvider
import java.time.Instant
import java.time.ZoneId

/** The device's current time zone at the moment of the choice; saved days are never recomputed (STK-07). */
class SystemLocalDateAdapter(private val zone: () -> ZoneId = ZoneId::systemDefault) : LocalDateProvider {
    override fun dateOf(epochMs: Long): LocalDateKey = LocalDateKey.of(Instant.ofEpochMilli(epochMs).atZone(zone()).toLocalDate())
}
