package com.callscope.app.domain.model

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification

data class ArchivedCallRecord(
    val id: Long,
    val providerCallId: Long?,
    val dateEpochMs: Long,
    val rawNumber: String,
    val normalizedNumber: String?,
    val countryIso: String?,
    val callType: CallTypeKind,
    val durationSeconds: Long,
    val cachedName: String?,
    val phoneAccountId: String?,
    val phoneAccountComponentName: String?,
    val featuresMask: Int,
    val featureFlags: List<String>,
    val originClassification: OriginClassification,
    val isRead: Boolean,
    val firstSeenEpochMs: Long,
    val lastSyncedEpochMs: Long,
)

enum class ImportStatus {
    IDLE,
    IN_PROGRESS,
    SUCCESS,
    PERMISSION_MISSING,
    ERROR,
}

data class SyncStatusSnapshot(
    val lastImportStartedEpochMs: Long?,
    val lastSuccessfulSyncEpochMs: Long?,
    val providerWatermarkDateMs: Long,
    val providerWatermarkModifiedMs: Long,
    val lastImportStatus: ImportStatus,
    val lastImportBatchCount: Int,
    val lastInsertedCount: Int,
    val lastUpdatedCount: Int,
    val lastUnchangedCount: Int,
    val lastErrorMessage: String?,
)

sealed interface ImportResult {
    data class Success(
        val totalProcessed: Int,
        val inserted: Int,
        val updated: Int,
        val unchanged: Int,
        val batchesProcessed: Int,
        val totalArchived: Int,
    ) : ImportResult

    data object PermissionMissing : ImportResult

    data class Error(val message: String) : ImportResult
}
