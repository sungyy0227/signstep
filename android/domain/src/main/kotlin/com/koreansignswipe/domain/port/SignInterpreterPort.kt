package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.*

/** Sends one photo to be read in [language]; the same [requestId] always goes with the same language. */
interface SignInterpreterPort {
    suspend fun interpret(
        requestId: String,
        language: String,
        photo: ByteArray,
        token: String,
    ): InterpretResult
}
