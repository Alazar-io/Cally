package com.callscope.app.domain.history

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.domain.contacts.ContactAnalyticsEngine
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.repository.ContactDirectorySnapshot
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

enum class HistoryCallTypeFilter(val label: String) {
    ALL("All Types"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
    REJECTED_BLOCKED("Rejected/Blocked"),
}

enum class HistoryDateFilter(val label: String, val days: Long?) {
    ALL_TIME("All Time", null),
    TODAY("Today", 0L),
    LAST_7_DAYS("7D", 7L),
    LAST_30_DAYS("30D", 30L),
    LAST_90_DAYS("90D", 90L),
}

object HistoryFilterEngine {

    fun filter(
        records: List<ArchivedCallRecord>,
        query: String,
        typeFilter: HistoryCallTypeFilter,
        dateFilter: HistoryDateFilter,
        simFilterAccountId: String? = null,
        directory: ContactDirectorySnapshot = ContactDirectorySnapshot(),
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<ArchivedCallRecord> {
        val trimmedQuery = query.trim().lowercase(Locale.US)
        val digitsQuery = trimmedQuery.filter { it.isDigit() }

        val minEpochMs: Long? = when (dateFilter) {
            HistoryDateFilter.ALL_TIME -> null
            HistoryDateFilter.TODAY -> {
                Instant.ofEpochMilli(nowEpochMs)
                    .atZone(zoneId)
                    .toLocalDate()
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
            }
            else -> dateFilter.days?.let { days -> nowEpochMs - (days * 86_400_000L) }
        }

        return records.filter { record ->
            val matchesDate = minEpochMs == null || record.dateEpochMs >= minEpochMs
            if (!matchesDate) return@filter false

            val matchesSim = simFilterAccountId == null || record.phoneAccountId == simFilterAccountId
            if (!matchesSim) return@filter false

            val matchesType = when (typeFilter) {
                HistoryCallTypeFilter.ALL -> true
                HistoryCallTypeFilter.INCOMING -> record.callType == CallTypeKind.Incoming
                HistoryCallTypeFilter.OUTGOING -> record.callType == CallTypeKind.Outgoing
                HistoryCallTypeFilter.MISSED -> record.callType == CallTypeKind.Missed
                HistoryCallTypeFilter.REJECTED_BLOCKED ->
                    record.callType == CallTypeKind.Rejected || record.callType == CallTypeKind.Blocked
            }
            if (!matchesType) return@filter false

            if (trimmedQuery.isEmpty()) return@filter true

            val resolvedName = ContactAnalyticsEngine.resolveContactIdentity(
                record = record,
                directory = directory,
                maskNumbers = false,
            ).displayName.lowercase(Locale.US)

            val cachedName = record.cachedName?.lowercase(Locale.US).orEmpty()
            val rawLower = record.rawNumber.lowercase(Locale.US)
            val normLower = record.normalizedNumber?.lowercase(Locale.US).orEmpty()
            val rawDigits = record.rawNumber.filter { it.isDigit() }

            resolvedName.contains(trimmedQuery) ||
                cachedName.contains(trimmedQuery) ||
                rawLower.contains(trimmedQuery) ||
                normLower.contains(trimmedQuery) ||
                (digitsQuery.isNotEmpty() && rawDigits.contains(digitsQuery))
        }
    }
}
