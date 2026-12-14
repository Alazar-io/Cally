package com.callscope.app.data.platform.calllog

/**
 * Pure Kotlin mapper and preliminary metadata inspector for CallLog rows.
 * Kept free of Android framework dependencies so every rule is unit-testable.
 */
object CallClassificationInspector {

    // Standard CallLog.Calls.TYPE integer values from android.provider.CallLog.Calls
    const val TYPE_INCOMING = 1
    const val TYPE_OUTGOING = 2
    const val TYPE_MISSED = 3
    const val TYPE_VOICEMAIL = 4
    const val TYPE_REJECTED = 5
    const val TYPE_BLOCKED = 6
    const val TYPE_ANSWERED_EXTERNALLY = 7

    // Standard CallLog.Calls.FEATURES bitmask constants
    const val FEATURE_VIDEO = 1
    const val FEATURE_PULLED_EXTERNALLY = 2
    const val FEATURE_HD_CALL = 4
    const val FEATURE_WIFI = 8
    const val FEATURE_ASSISTED_DIALING_USED = 16
    const val FEATURE_RTT = 32
    const val FEATURE_VOLTE = 64

    private val knownCellularComponentTokens = listOf(
        "com.android.phone",
        "TelephonyConnectionService",
        "com.android.services.telephony",
        "com.samsung.android.incallui",
        "com.sec.android.phone",
    )

    fun mapCallType(rawType: Int): CallTypeKind {
        return when (rawType) {
            TYPE_INCOMING -> CallTypeKind.Incoming
            TYPE_OUTGOING -> CallTypeKind.Outgoing
            TYPE_MISSED -> CallTypeKind.Missed
            TYPE_VOICEMAIL -> CallTypeKind.Voicemail
            TYPE_REJECTED -> CallTypeKind.Rejected
            TYPE_BLOCKED -> CallTypeKind.Blocked
            TYPE_ANSWERED_EXTERNALLY -> CallTypeKind.AnsweredExternally
            else -> CallTypeKind.Unknown(rawType)
        }
    }

    fun decodeFeatureFlags(featuresMask: Int): List<String> {
        if (featuresMask == 0) return emptyList()
        val flags = mutableListOf<String>()
        if ((featuresMask and FEATURE_VIDEO) != 0) flags.add("Video")
        if ((featuresMask and FEATURE_PULLED_EXTERNALLY) != 0) flags.add("PulledExternally")
        if ((featuresMask and FEATURE_HD_CALL) != 0) flags.add("HD")
        if ((featuresMask and FEATURE_WIFI) != 0) flags.add("Wi-Fi")
        if ((featuresMask and FEATURE_ASSISTED_DIALING_USED) != 0) flags.add("AssistedDialing")
        if ((featuresMask and FEATURE_RTT) != 0) flags.add("RTT")
        if ((featuresMask and FEATURE_VOLTE) != 0) flags.add("VoLTE")
        val knownMask = FEATURE_VIDEO or
            FEATURE_PULLED_EXTERNALLY or
            FEATURE_HD_CALL or
            FEATURE_WIFI or
            FEATURE_ASSISTED_DIALING_USED or
            FEATURE_RTT or
            FEATURE_VOLTE
        val unknownBits = featuresMask and knownMask.inv()
        if (unknownBits != 0) {
            flags.add("Other(0x${unknownBits.toString(16)})")
        }
        return flags
    }

    /**
     * Classifies a record preliminarily by examining [phoneAccountComponentName] without discarding
     * uncertain rows. Verified on-device metadata is required before finalizing filter rules.
     */
    fun classifyOrigin(phoneAccountComponentName: String?): OriginClassification {
        val component = phoneAccountComponentName?.trim().orEmpty()
        if (component.isEmpty()) {
            return OriginClassification.UNCLASSIFIED
        }
        val matchesSystemTelephony = knownCellularComponentTokens.any { token ->
            component.contains(token, ignoreCase = true)
        }
        return if (matchesSystemTelephony) {
            OriginClassification.CELLULAR_CANDIDATE
        } else {
            OriginClassification.THIRD_PARTY_APP_CANDIDATE
        }
    }

    /**
     * Produces a safe, truncated hint of PHONE_ACCOUNT_ID for diagnostics (for example, to see
     * whether distinct SIM slot IDs exist without exposing full ICCID/IMSI-derived identifiers).
     */
    fun redactAccountIdHint(phoneAccountId: String?): String? {
        val trimmed = phoneAccountId?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return if (trimmed.length <= 4) {
            "len=${trimmed.length}"
        } else {
            "…${trimmed.takeLast(4)} (len=${trimmed.length})"
        }
    }

    fun summarize(records: List<CallLogSampleRecord>): CallLogMetadataSummary {
        val components = records
            .mapNotNull { it.phoneAccountComponentName?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()
            .sorted()

        return CallLogMetadataSummary(
            totalSampled = records.size,
            distinctComponentNames = components,
            rowsWithPhoneAccountId = records.count { it.hasPhoneAccountId },
            cellularCandidateCount = records.count { it.originClassification == OriginClassification.CELLULAR_CANDIDATE },
            thirdPartyCandidateCount = records.count { it.originClassification == OriginClassification.THIRD_PARTY_APP_CANDIDATE },
            unclassifiedCount = records.count { it.originClassification == OriginClassification.UNCLASSIFIED },
            observedFeatureFlags = records.flatMap { it.featureFlags }.toSet(),
        )
    }
}
