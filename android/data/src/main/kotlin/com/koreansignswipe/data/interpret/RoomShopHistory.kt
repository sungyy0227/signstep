package com.koreansignswipe.data.interpret

import com.koreansignswipe.data.storage.ShopInterpretationEntity
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.ShopHistoryPort
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * FR-42 saved shops: a row per request ID in Room and the normalised photo as `<requestId>.jpg` in [dir]
 * (app-private storage, not the cache, so it is not cleared by the system). The photo is written before
 * the row, so a listed shop always has its photo unless the user's storage lost it.
 */
class RoomShopHistory(private val db: SignSwipeDatabase, private val dir: File) : ShopHistoryPort {
    private val lock = Any()

    private fun fileFor(id: String): File? = File(dir, "$id.jpg").takeIf { ID.matches(id) }

    override fun observe(): Flow<List<SavedShop>> =
        db.shopDao().observe().map { rows ->
            rows.mapNotNull { row ->
                runCatching {
                        SavedShop(
                            ShopInterpretation(
                                row.requestId,
                                InterpretStatus.valueOf(row.status),
                                row.categoryId,
                                row.descriptionId,
                                DescriptionLevel.valueOf(row.level),
                                row.taxonomyVersion,
                                row.modelVersion,
                            ),
                            row.savedAt,
                        )
                    }
                    .getOrNull()
            }
        }

    override suspend fun save(interpretation: ShopInterpretation, photo: ByteArray, savedAtMs: Long): Boolean =
        withContext(Dispatchers.IO) {
            val i = interpretation
            val file = fileFor(i.requestId)
            val category = i.categoryId
            val description = i.descriptionId
            val level = i.level
            if (file == null || i.status != InterpretStatus.IDENTIFIED || category == null || description == null || level == null)
                return@withContext false
            try {
                val dao = db.shopDao()
                if (dao.count(i.requestId) > 0) return@withContext true
                synchronized(lock) {
                    dir.mkdirs()
                    val temp = File(dir, "${i.requestId}.tmp")
                    temp.writeBytes(photo)
                    check(temp.renameTo(file) || (file.delete() && temp.renameTo(file)))
                }
                val row = ShopInterpretationEntity(i.requestId, i.status.name, category, description, level.name,
                    i.taxonomyVersion, i.modelVersion, savedAtMs)
                dao.insert(row)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    override suspend fun photo(requestId: String): ByteArray? =
        withContext(Dispatchers.IO) { fileFor(requestId)?.takeIf { it.isFile }?.let { runCatching { it.readBytes() }.getOrNull() } }

    override suspend fun delete(requestId: String) {
        withContext(Dispatchers.IO) {
            db.shopDao().delete(requestId)
            fileFor(requestId)?.delete()
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            db.shopDao().clear()
            synchronized(lock) { dir.listFiles()?.filter { it.isFile }?.forEach { it.delete() } }
        }
    }

    companion object {
        /** Request IDs are UUIDs; anything else is never turned into a file name. */
        private val ID = Regex("[0-9A-Za-z-]{1,64}")
    }
}
