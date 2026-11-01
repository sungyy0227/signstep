package com.koreansignswipe.data.storage

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * FR-54 Saved Signs: one interpreted sign with its words exactly as written, in the [language] they were written
 * in (FR-57). The photo is a file named after [requestId], never a column.
 */
@Entity(tableName = "saved_signs")
data class SavedSignEntity(
    @PrimaryKey val requestId: String,
    val koreanText: String,
    val meaning: String,
    val termsJson: String,
    val context: String,
    val language: String,
    val interpretVersion: String,
    val modelVersion: String,
    val savedAt: Long,
)

@Dao
interface SavedSignDao {
    @Query("SELECT * FROM saved_signs ORDER BY savedAt DESC, requestId")
    fun observe(): Flow<List<SavedSignEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(row: SavedSignEntity): Long

    @Query("SELECT COUNT(*) FROM saved_signs WHERE requestId=:id") suspend fun count(id: String): Int

    @Query("DELETE FROM saved_signs WHERE requestId=:id") suspend fun delete(id: String)
}
