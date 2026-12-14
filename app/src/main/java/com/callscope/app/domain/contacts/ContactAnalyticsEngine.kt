package com.callscope.app.domain.contacts

import com.callscope.app.core.util.PhoneNumberMasker
import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.domain.analytics.CallAnalyticsEngine
import com.callscope.app.domain.analytics.ContactGroupIdentity
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.repository.ContactDirectorySnapshot
import java.util.Locale

enum class ContactSortOption(val label: String) {
    MOST_CALLS("Most Calls"),
    MOST_DURATION("Talk Time"),
    RECENT("Recent"),
}

data class ContactProfileSummary(
    val contactKey: String,
    val displayName: String,
    val lookupKey: String?,
    val isResolvedContact: Boolean,
    val associatedNumbersDisplay: List<String>,
    val totalCalls: Int,
    val completedCalls: Int,
    val incomingCount: Int,
    val outgoingCompletedCount: Int,
    val outgoingAttemptedCount: Int,
    val missedCount: Int,
    val rejectedBlockedCount: Int,
    val totalDurationSeconds: Long,
    val averageCompletedDurationSeconds: Long,
    val longestCallSeconds: Long,
    val lastCallEpochMs: Long,
    val calls: List<ArchivedCallRecord>,
)

object ContactAnalyticsEngine {

    private val specialPresentationValues = setOf("-1", "-2", "-3", "unknown", "private", "restricted", "anonymous")

    fun resolveContactIdentity(
        record: ArchivedCallRecord,
        directory: ContactDirectorySnapshot,
        maskNumbers: Boolean,
    ): ContactGroupIdentity {
        val rawTrimmed = record.rawNumber.trim()
        val isUnknown = rawTrimmed.isEmpty() || rawTrimmed.lowercase(Locale.US) in specialPresentationValues
        val normalized = if (isUnknown) null else record.normalizedNumber?.trim()?.takeIf { it.isNotEmpty() }
        val digitsKey = if (isUnknown) "" else rawTrimmed.filter { it.isDigit() || it == '+' }

        val lookupKey = if (!isUnknown) {
            normalized?.let { directory.lookupKeyByNumberKey[it] }
                ?: digitsKey.takeIf { it.isNotEmpty() }?.let { directory.lookupKeyByNumberKey[it] }
        } else {
            null
        }

        val directoryName = lookupKey?.let { directory.namesByLookupKey[it] }
        val numberDisplay = if (maskNumbers) {
            PhoneNumberMasker.mask(rawTrimmed)
        } else {
            rawTrimmed.ifBlank { "Unknown / Withheld" }
        }

        if (lookupKey != null && directoryName != null) {
            return ContactGroupIdentity(
                key = "contact:$lookupKey",
                displayName = directoryName,
                representativeNumber = numberDisplay,
                hasContactName = true,
            )
        }

        val cached = record.cachedName?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            cached != null -> ContactGroupIdentity(
                key = "name:${cached.lowercase(Locale.US)}",
                displayName = cached,
                representativeNumber = numberDisplay,
                hasContactName = true,
            )

            normalized != null -> ContactGroupIdentity(
                key = "num:$normalized",
                displayName = numberDisplay,
                representativeNumber = numberDisplay,
                hasContactName = false,
            )

            !isUnknown && digitsKey.isNotEmpty() -> ContactGroupIdentity(
                key = "raw:$digitsKey",
                displayName = numberDisplay,
                representativeNumber = numberDisplay,
                hasContactName = false,
            )

            else -> ContactGroupIdentity(
                key = "unknown",
                displayName = "Unknown / Withheld",
                representativeNumber = "Unknown / Withheld",
                hasContactName = false,
            )
        }
    }

    fun buildProfiles(
        records: List<ArchivedCallRecord>,
        directory: ContactDirectorySnapshot,
        maskNumbers: Boolean,
        query: String = "",
        sortOption: ContactSortOption = ContactSortOption.MOST_CALLS,
    ): List<ContactProfileSummary> {
        val grouped = records
            .map { record -> resolveContactIdentity(record, directory, maskNumbers) to record }
            .groupBy { (identity, _) -> identity.key }

        val summaries = grouped.map { (_, pairs) ->
            val identity = pairs.first().first
            val groupRecords = pairs.map { it.second }
            val lookupKey = if (identity.key.startsWith("contact:")) {
                identity.key.removePrefix("contact:")
            } else {
                null
            }

            val breakdown = CallAnalyticsEngine.computeBreakdown(groupRecords)
            val numbersFromCalls = groupRecords
                .map { it.rawNumber.trim() }
                .filter { it.isNotEmpty() && it.lowercase(Locale.US) !in specialPresentationValues }
                .distinct()
            val numbersFromDirectory = lookupKey?.let { directory.numbersByLookupKey[it] }.orEmpty()
            val allRawNumbers = (numbersFromDirectory + numbersFromCalls).distinct()
            val displayNumbers = if (allRawNumbers.isEmpty()) {
                listOf("Unknown / Withheld")
            } else if (maskNumbers) {
                allRawNumbers.map { PhoneNumberMasker.mask(it) }.distinct()
            } else {
                allRawNumbers
            }

            ContactProfileSummary(
                contactKey = identity.key,
                displayName = identity.displayName,
                lookupKey = lookupKey,
                isResolvedContact = lookupKey != null || identity.hasContactName,
                associatedNumbersDisplay = displayNumbers,
                totalCalls = groupRecords.size,
                completedCalls = breakdown.completedCalls,
                incomingCount = breakdown.incomingTotalCount,
                outgoingCompletedCount = breakdown.outgoingCompletedCount,
                outgoingAttemptedCount = breakdown.outgoingAttemptedCount,
                missedCount = breakdown.missedCount,
                rejectedBlockedCount = breakdown.rejectedCount + breakdown.blockedCount,
                totalDurationSeconds = breakdown.totalDurationSeconds,
                averageCompletedDurationSeconds = breakdown.averageCompletedDurationSeconds,
                longestCallSeconds = breakdown.longestCallSeconds,
                lastCallEpochMs = groupRecords.maxOfOrNull { it.dateEpochMs } ?: 0L,
                calls = groupRecords.sortedByDescending { it.dateEpochMs },
            )
        }

        val trimmedQuery = query.trim().lowercase(Locale.US)
        val filtered = if (trimmedQuery.isEmpty()) {
            summaries
        } else {
            summaries.filter { profile ->
                profile.displayName.lowercase(Locale.US).contains(trimmedQuery) ||
                    profile.calls.any { call ->
                        call.rawNumber.lowercase(Locale.US).contains(trimmedQuery) ||
                            (call.normalizedNumber?.lowercase(Locale.US)?.contains(trimmedQuery) == true)
                    }
            }
        }

        return when (sortOption) {
            ContactSortOption.MOST_CALLS -> filtered.sortedByDescending { it.totalCalls }
            ContactSortOption.MOST_DURATION -> filtered.sortedByDescending { it.totalDurationSeconds }
            ContactSortOption.RECENT -> filtered.sortedByDescending { it.lastCallEpochMs }
        }
    }
}
