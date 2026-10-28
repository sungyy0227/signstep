package com.koreansignswipe.data.storage

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** FR-42: one saved shop. Only IDs are kept; the words come from the bundle in the app language when shown. */
@Entity(tableName = "shop_interpretations")
data class ShopInterpretationEntity(
    @PrimaryKey val requestId: String,
    val status: String,
    val categoryId: String,
    val descriptionId: String,
    val level: String,
    val taxonomyVersion: String,
    val modelVersion: String,
    val savedAt: Long,
)

@Dao
interface ShopInterpretationDao {
    @Query("SELECT * FROM shop_interpretations ORDER BY savedAt DESC, requestId")
    fun observe(): Flow<List<ShopInterpretationEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(row: ShopInterpretationEntity): Long

    @Query("SELECT COUNT(*) FROM shop_interpretations WHERE requestId=:id") suspend fun count(id: String): Int

    @Query("DELETE FROM shop_interpretations WHERE requestId=:id") suspend fun delete(id: String)

    @Query("DELETE FROM shop_interpretations") suspend fun clear()
}
