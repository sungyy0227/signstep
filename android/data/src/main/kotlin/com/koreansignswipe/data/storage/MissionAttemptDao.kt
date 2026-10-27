package com.koreansignswipe.data.storage

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MissionAttemptDao {
    @Query("SELECT * FROM mission_attempts WHERE attemptId=:id")
    suspend fun find(id: String): MissionAttemptEntity?

    @Query("SELECT * FROM mission_attempts") suspend fun all(): List<MissionAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: MissionAttemptEntity)

    @Query("DELETE FROM mission_attempts") suspend fun clear()

    @Query("SELECT COALESCE((SELECT generation FROM mission_epoch WHERE id=1),0)")
    suspend fun generation(): Long

    @Query("SELECT COALESCE((SELECT generation FROM mission_epoch WHERE id=1),0)")
    fun observeGeneration(): Flow<Long>

    @Query("INSERT OR IGNORE INTO mission_epoch(id,generation) VALUES(1,0)")
    suspend fun ensureEpoch()

    @Query("UPDATE mission_epoch SET generation=generation+1 WHERE id=1")
    suspend fun incrementEpoch()

    @Transaction
    suspend fun reset() {
        clear()
        ensureEpoch()
        incrementEpoch()
    }
}
