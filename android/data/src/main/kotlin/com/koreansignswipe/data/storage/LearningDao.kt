package com.koreansignswipe.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Raw rows only. Ordering of the commit steps lives in [RoomLearningStore], inside one transaction. */
@Dao
interface LearningDao {
    @Query("SELECT * FROM learning_state WHERE singletonId = 1")
    suspend fun state(): LearningStateEntity?

    @Query("SELECT * FROM learning_state WHERE singletonId = 1")
    fun observeState(): Flow<LearningStateEntity?>

    @Upsert
    suspend fun writeState(state: LearningStateEntity)

    @Query("SELECT * FROM study_history ORDER BY position")
    suspend fun history(): List<StudyHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHistory(rows: List<StudyHistoryEntity>)

    /** Undo drops the newest rows and Reset drops them all; ordinary commits only append. */
    @Query("DELETE FROM study_history WHERE position >= :from")
    suspend fun deleteHistoryFrom(from: Int)

    @Query("SELECT * FROM command_receipts WHERE commandId = :commandId")
    suspend fun receipt(commandId: String): CommandReceiptEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReceipt(receipt: CommandReceiptEntity)

    /** Keeps the [keep] most recent receipts; older commands are still blocked by their stale revision. */
    @Query("DELETE FROM command_receipts WHERE commandId NOT IN (SELECT commandId FROM command_receipts ORDER BY committedRevision DESC LIMIT :keep)")
    suspend fun pruneReceipts(keep: Int)

    @Query("SELECT COUNT(*) FROM command_receipts")
    suspend fun receiptCount(): Int
}
