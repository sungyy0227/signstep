package com.koreansignswipe.data.interpret

import com.koreansignswipe.data.storage.SavedSignEntity
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.SavedSignsPort
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * FR-54~58 Saved Signs: a row per request ID in Room and the normalised photo as `<requestId>.jpg` in [dir]
 * (app-private storage, not the cache, so the system does not clear it). The photo is written first and removed
 * again if the row cannot be written, so a listed sign has its photo unless the device lost it. [legacy] is the old
 * saved-shops photo folder, removed on first use (user decision 2026-11-01).
 */
class RoomSavedSigns(private val db: SignSwipeDatabase, private val dir: File, private val legacy: File? = null) : SavedSignsPort {
    private val lock = Any()

    private fun fileFor(id: String): File? = File(dir, "$id.jpg").takeIf { ID.matches(id) }

    private fun removeLegacy() {
        legacy?.takeIf { it.exists() }?.let { runCatching { it.deleteRecursively() } }
    }

    override fun observe(): Flow<List<SavedSign>> =
        db.signDao().observe()
            .map { rows -> rows.mapNotNull { row -> runCatching { SavedSign(row.interpretation(), row.savedAt) }.getOrNull() } }
            .onStart { removeLegacy() }
            .flowOn(Dispatchers.IO)

    override suspend fun save(interpretation: SignInterpretation, photo: ByteArray, savedAtMs: Long): Boolean =
        withContext(Dispatchers.IO) {
            val i = interpretation
            val file = fileFor(i.requestId)
            if (file == null || i.status != SignReadStatus.READ || photo.isEmpty()) return@withContext false
            try {
                val dao = db.signDao()
                if (dao.count(i.requestId) > 0) return@withContext true
                synchronized(lock) {
                    dir.mkdirs()
                    val temp = File(dir, "${i.requestId}.tmp")
                    temp.writeBytes(photo)
                    check(temp.renameTo(file) || (file.delete() && temp.renameTo(file)))
                }
                try {
                    dao.insert(i.entity(savedAtMs))
                } catch (e: Exception) {
                    file.delete()
                    throw e
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                File(dir, "${i.requestId}.tmp").delete()
                false
            }
        }

    override suspend fun photo(requestId: String): ByteArray? =
        withContext(Dispatchers.IO) { fileFor(requestId)?.takeIf { it.isFile }?.let { runCatching { it.readBytes() }.getOrNull() } }

    override suspend fun delete(requestId: String) {
        withContext(Dispatchers.IO) {
            db.signDao().delete(requestId)
            fileFor(requestId)?.delete()
        }
    }

    private fun SignInterpretation.entity(savedAt: Long) =
        SavedSignEntity(
            requestId, koreanText, meaning,
            JSONArray(terms.map { JSONObject().put("korean", it.korean).put("explanation", it.explanation).put("isName", it.isName) }).toString(),
            context, language, interpretVersion, modelVersion, savedAt,
        )

    /** Read back through the same checks as a Worker answer; a damaged row is skipped, not shown half. */
    private fun SavedSignEntity.interpretation(): SignInterpretation =
        signInterpretation(
            JSONObject().put("requestId", requestId).put("status", SignReadStatus.READ.name).put("koreanText", koreanText)
                .put("meaning", meaning).put("terms", JSONArray(termsJson)).put("context", context).put("language", language)
                .put("interpretVersion", interpretVersion).put("modelVersion", modelVersion)
        )

    companion object {
        /** Request IDs are UUIDs; anything else is never turned into a file name. */
        private val ID = Regex("[0-9A-Za-z-]{1,64}")
    }
}
