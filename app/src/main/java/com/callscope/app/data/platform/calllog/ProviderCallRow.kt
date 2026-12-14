package com.callscope.app.data.platform.calllog

data class ProviderCallRow(
    val providerCallId: Long,
    val rawNumber: String,
    val normalizedNumber: String?,
    val countryIso: String?,
    val callType: Int,
    val dateEpochMs: Long,
    val durationSeconds: Long,
    val cachedName: String?,
    val phoneAccountId: String?,
    val phoneAccountComponentName: String?,
    val featuresMask: Int,
    val isRead: Boolean,
    val providerLastModifiedMs: Long,
)

data class CallLogPageAnchor(
    val dateEpochMs: Long,
    val providerCallId: Long,
)

sealed interface ProviderBatchResult {
    data class Success(
        val rows: List<ProviderCallRow>,
        val nextAnchor: CallLogPageAnchor?,
        val hasMore: Boolean,
    ) : ProviderBatchResult

    data object PermissionMissing : ProviderBatchResult

    data class Error(
        val message: String,
        val isRecoverable: Boolean = true,
    ) : ProviderBatchResult
}
