package com.koreansignswipe.ui.format

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.time.format.DateTimeFormatter as JavaFormatter

/** SC-07 dates in the device's time zone, like the prototype's en-GB "25 Oct 2026, 14:20". */
object DateTimeFormatter {
    fun format(epochMs: Long, locale: Locale, zone: ZoneId): String =
        JavaFormatter.ofPattern(if (locale.language in listOf("ja", "zh")) "yyyy年M月d日 HH:mm" else "d MMM yyyy, HH:mm", locale).format(Instant.ofEpochMilli(epochMs).atZone(zone))
}
