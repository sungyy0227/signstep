package com.koreansignswipe.domain.port

/** Command and session ids; replaced by a sequence in tests. */
fun interface IdGenerator {
    fun next(): String
}
