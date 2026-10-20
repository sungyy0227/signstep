package com.koreansignswipe.domain.port

/** Wall-clock milliseconds since the Unix epoch, never elapsed uptime. */
fun interface EpochClock {
    fun nowMs(): Long
}
