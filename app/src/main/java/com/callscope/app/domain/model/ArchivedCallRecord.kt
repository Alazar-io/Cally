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

enum class SyncTrigger(val label: String) {
    MANUAL_FULL("Manual Full"),
    MANUAL_INCREMENTAL("Manual Sync"),
    FOREGROUND_RESUME("Foreground Refresh"),
    CONTENT_OBSERVER("Live Call-Log Observer"),
    BACKGROUND_PERIODIC("Background Worker"),
}

enum class SyncMode {
    INCREMENTAL,
    FULL,
}

enum class ImportStatus {
    IDLE,
    IN_PROGRESS,
    SUCCESS,
    RETRY_SCHEDULED,
    PERMISSION_MISSING,
    ERROR,
}

data class SyncStatusSnapshot(
    val lastImportStartedEpochMs: Long?,
    val lastSuccessfulSyncEpochMs: Long?,
    val providerWatermarkDateMs: Long,
    val providerWatermarkModifiedMs: Long,
    val lastSyncTrigger: SyncTrigger?,
    val lastImportStatus: ImportStatus,
    val consecutiveFailureCount: Int,
    val lastImportBatchCount: Int,
    val lastInsertedCount: Int,
    val lastUpdatedCount: Int,
    val lastUnchangedCount: Int,
    val lastErrorMessage: String?,
)

enum class BackgroundScheduleState(val label: String) {
    NOT_SCHEDULED("Not scheduled"),
    ENQUEUED("Scheduled (every 6h, battery not low)"),
    RUNNING("Running in background"),
    BLOCKED("Waiting for constraints"),
    FAILED("Failed"),
    CANCELLED("Cancelled"),
}

data class BackgroundSyncScheduleInfo(
    val state: BackgroundScheduleState,
    val runAttemptCount: Int = 0,
    val nextScheduleTimeMs: Long? = null,
)

sealed interface ImportResult {
    data class Success(
        val totalProcessed: Int,
        val inserted: Int,
        val updated: Int,
        val unchanged: Int,
        val batchesProcessed: Int,
        val totalArchived: Int,
        val modeUsed: SyncMode,
    ) : ImportResult

    data object AlreadyInProgress : ImportResult

    data object PermissionMissing : ImportResult

    data class Error(
        val message: String,
        val isRecoverable: Boolean,
    ) : ImportResult
}
