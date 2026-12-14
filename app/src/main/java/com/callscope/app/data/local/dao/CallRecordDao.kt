package com.callscope.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.callscope.app.data.local.entity.CallRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CallRecordDao {

    @Query("SELECT * FROM call_records ORDER BY date_epoch_ms DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<CallRecordEntity>>

    @Query("SELECT * FROM call_records ORDER BY date_epoch_ms DESC, id DESC")
    fun observeAll(): Flow<List<CallRecordEntity>>

    @Query("SELECT COUNT(*) FROM call_records")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM call_records")
    suspend fun countAll(): Int

    @Query(
        """
        SELECT * FROM call_records
        WHERE provider_call_id = :providerCallId
          AND date_epoch_ms = :dateEpochMs
          AND raw_number = :rawNumber
        LIMIT 1
        """
    )
    suspend fun findByProviderIdentity(
        providerCallId: Long,
        dateEpochMs: Long,
        rawNumber: String,
    ): CallRecordEntity?

    @Query("SELECT * FROM call_records WHERE base_fingerprint = :baseFingerprint ORDER BY collision_ordinal ASC")
    suspend fun findByBaseFingerprint(baseFingerprint: String): List<CallRecordEntity>

    @Query("SELECT * FROM call_records WHERE dedup_key = :dedupKey LIMIT 1")
    suspend fun findByDedupKey(dedupKey: String): CallRecordEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CallRecordEntity): Long

    @Update
    suspend fun update(entity: CallRecordEntity)

    @Query("DELETE FROM call_records")
    suspend fun deleteAll()

    @Query("SELECT * FROM call_records ORDER BY date_epoch_ms DESC, id DESC")
    suspend fun getAllOrdered(): List<CallRecordEntity>
}
