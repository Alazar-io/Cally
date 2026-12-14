package com.callscope.app.data.platform.calllog

/**
 * Mapped call-log types from [android.provider.CallLog.Calls.TYPE].
 */
sealed interface CallTypeKind {
    val label: String

    data object Incoming : CallTypeKind {
        override val label: String = "Incoming"
    }

    data object Outgoing : CallTypeKind {
        override val label: String = "Outgoing"
    }

    data object Missed : CallTypeKind {
        override val label: String = "Missed"
    }

    data object Rejected : CallTypeKind {
        override val label: String = "Rejected"
    }

    data object Blocked : CallTypeKind {
        override val label: String = "Blocked"
    }

    data object Voicemail : CallTypeKind {
        override val label: String = "Voicemail"
    }

    data object AnsweredExternally : CallTypeKind {
        override val label: String = "Answered Externally"
    }

    data class Unknown(val rawType: Int) : CallTypeKind {
        override val label: String = "Unknown ($rawType)"
    }
}

/**
 * Preliminary, non-destructive origin classification for Milestone 0 metadata inspection.
 * Records are never discarded based on this classification.
 */
enum class OriginClassification(val label: String) {
    CELLULAR_CANDIDATE("Cellular Candidate"),
    THIRD_PARTY_APP_CANDIDATE("Third-Party / VoIP Candidate"),
    UNCLASSIFIED("Unclassified"),
}

data class CallLogSampleRecord(
    val id: Long,
    val displayTitle: String,
    val hasContactName: Boolean,
    val callType: CallTypeKind,
    val dateEpochMs: Long,
    val durationSeconds: Long,
    val phoneAccountComponentName: String?,
    val hasPhoneAccountId: Boolean,
    val phoneAccountIdHint: String?,
    val featuresMask: Int,
    val featureFlags: List<String>,
    val originClassification: OriginClassification,
)

data class CallLogMetadataSummary(
    val totalSampled: Int,
    val distinctComponentNames: List<String>,
    val rowsWithPhoneAccountId: Int,
    val cellularCandidateCount: Int,
    val thirdPartyCandidateCount: Int,
    val unclassifiedCount: Int,
    val observedFeatureFlags: Set<String>,
)

sealed interface CallLogSampleResult {
    data class Success(
        val records: List<CallLogSampleRecord>,
        val summary: CallLogMetadataSummary,
    ) : CallLogSampleResult

    data object PermissionMissing : CallLogSampleResult

    data class Error(val message: String) : CallLogSampleResult
}
