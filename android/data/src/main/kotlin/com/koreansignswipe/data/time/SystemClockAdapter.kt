package com.koreansignswipe.data.time

import com.koreansignswipe.domain.port.EpochClock

class SystemClockAdapter : EpochClock {
    override fun nowMs(): Long = System.currentTimeMillis()
}
