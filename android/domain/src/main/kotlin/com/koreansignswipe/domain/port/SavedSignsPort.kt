package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.SavedSign
import com.koreansignswipe.domain.model.SignInterpretation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * FR-54~58 Saved Signs: interpreted signs kept on this device with their photo and the words as they were written.
 * Reading them never needs the interpreter or a scan. Separate from learning: reset does not touch them.
 */
interface SavedSignsPort {
    /** Newest first. */
    fun observe(): Flow<List<SavedSign>>

    /** Keeps a READ result and its photo once per request ID; true when it is kept (now or already). */
    suspend fun save(interpretation: SignInterpretation, photo: ByteArray, savedAtMs: Long): Boolean

    /** The saved photo, or null when it is gone. */
    suspend fun photo(requestId: String): ByteArray?

    /** Removes one record and its photo; nothing else. */
    suspend fun delete(requestId: String)
}

object NoSavedSigns : SavedSignsPort {
    override fun observe(): Flow<List<SavedSign>> = flowOf(emptyList())
    override suspend fun save(interpretation: SignInterpretation, photo: ByteArray, savedAtMs: Long) = false
    override suspend fun photo(requestId: String): ByteArray? = null
    override suspend fun delete(requestId: String) {}
}
