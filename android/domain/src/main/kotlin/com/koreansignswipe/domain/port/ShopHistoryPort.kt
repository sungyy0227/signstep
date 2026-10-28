package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.SavedShop
import com.koreansignswipe.domain.model.ShopInterpretation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * FR-42 saved shops: interpreted storefronts kept on this device so they can be read again. Only the IDs and the
 * photo are kept; the words are looked up in the app language each time they are shown. Separate from learning.
 */
interface ShopHistoryPort {
    /** Newest first. */
    fun observe(): Flow<List<SavedShop>>

    /** Keeps an IDENTIFIED result and its photo once per request ID; true when it is kept (now or already). */
    suspend fun save(interpretation: ShopInterpretation, photo: ByteArray, savedAtMs: Long): Boolean

    /** The saved photo, or null when it is gone. */
    suspend fun photo(requestId: String): ByteArray?

    suspend fun delete(requestId: String)

    /** Reset: every saved shop and photo. */
    suspend fun clear()
}

object NoShopHistory : ShopHistoryPort {
    override fun observe(): Flow<List<SavedShop>> = flowOf(emptyList())
    override suspend fun save(interpretation: ShopInterpretation, photo: ByteArray, savedAtMs: Long) = false
    override suspend fun photo(requestId: String): ByteArray? = null
    override suspend fun delete(requestId: String) {}
    override suspend fun clear() {}
}
