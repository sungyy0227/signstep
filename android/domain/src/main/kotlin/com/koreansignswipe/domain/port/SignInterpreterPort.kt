package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.*

interface SignInterpreterPort {
    suspend fun interpret(
        requestId: String,
        taxonomyVersion: String,
        photo: ByteArray,
        token: String,
    ): InterpretResult
}

/** The bundled shop taxonomy: its version, and the words for a category and description in a language. */
interface ShopTaxonomyPort {
    suspend fun version(): String?

    suspend fun label(locale: String, categoryId: String, descriptionId: String): ShopLabelResult

    suspend fun categoryNames(locale: String): List<String>
}
