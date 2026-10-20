package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.IdGenerator

/** Deterministic epoch clock; moves only when a test says so (including backwards). */
class FixedClock(var nowMs: Long = 1_000L) : EpochClock {
    override fun nowMs(): Long = nowMs

    fun advanceBy(deltaMs: Long) {
        nowMs += deltaMs
    }
}

/** `prefix-1`, `prefix-2`, ... in call order. */
class SequenceIds(private val prefix: String = "id") : IdGenerator {
    private var counter = 0

    override fun next(): String = "$prefix-${++counter}"
}
