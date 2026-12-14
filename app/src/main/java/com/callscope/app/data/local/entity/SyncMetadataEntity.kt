package com.callscope.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "last_import_started_epoch_ms")
    val lastImportStartedEpochMs: Long?,
    @ColumnInfo(name = "last_successful_sync_epoch_ms")
    val lastSuccessfulSyncEpochMs: Long?,
    @ColumnInfo(name = "provider_watermark_date_ms")
    val providerWatermarkDateMs: Long,
    @ColumnInfo(name = "provider_watermark_modified_ms")
    val providerWatermarkModifiedMs: Long,
    @ColumnInfo(name = "last_sync_trigger")
    val lastSyncTrigger: String?,
    @ColumnInfo(name = "last_import_status")
    val lastImportStatus: String,
    @ColumnInfo(name = "consecutive_failure_count")
    val consecutiveFailureCount: Int = 0,
    @ColumnInfo(name = "last_import_batch_count")
    val lastImportBatchCount: Int,
    @ColumnInfo(name = "last_inserted_count")
    val lastInsertedCount: Int,
    @ColumnInfo(name = "last_updated_count")
    val lastUpdatedCount: Int,
    @ColumnInfo(name = "last_unchanged_count")
    val lastUnchangedCount: Int,
    @ColumnInfo(name = "last_error_message")
    val lastErrorMessage: String?,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
