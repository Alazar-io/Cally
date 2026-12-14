package com.callscope.app.domain.backup

const val CURRENT_BACKUP_FORMAT_VERSION = 1
const val BACKUP_APP_ID = "com.callscope.app"

enum class RestoreMode {
    MERGE,
    REPLACE,
}

data class BackupCallRecord(
    val providerCallId: Long?,
    val baseFingerprint: String,
    val dedupKey: String,
    val collisionOrdinal: Int,
    val dateEpochMs: Long,
    val rawNumber: String,
    val normalizedNumber: String?,
    val countryIso: String?,
    val callType: Int,
    val durationSeconds: Long,
    val cachedName: String?,
    val phoneAccountId: String?,
    val phoneAccountComponentName: String?,
    val featuresMask: Int,
    val originClassification: String,
    val isRead: Boolean,
    val providerLastModifiedMs: Long,
    val firstSeenEpochMs: Long,
    val lastSyncedEpochMs: Long,
)

data class BackupDocument(
    val appId: String = BACKUP_APP_ID,
    val formatVersion: Int = CURRENT_BACKUP_FORMAT_VERSION,
    val exportedAtEpochMs: Long,
    val recordCount: Int,
    val payloadSha256: String,
    val records: List<BackupCallRecord>,
)

sealed interface BackupParseResult {
    data class Valid(val document: BackupDocument) : BackupParseResult
    data class Invalid(val reason: String) : BackupParseResult
    data class UnsupportedVersion(val version: Int) : BackupParseResult
}

sealed interface RestoreResult {
    data class Success(
        val mode: RestoreMode,
        val inserted: Int,
        val skippedDuplicates: Int,
        val totalArchivedAfter: Int,
    ) : RestoreResult

    data class Error(val message: String) : RestoreResult
}
