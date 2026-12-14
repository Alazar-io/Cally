package com.callscope.app.domain.history

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.repository.ContactDirectorySnapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class HistoryFilterEngineTest {

    private val nowMs = Instant.parse("2026-12-14T15:00:00Z").toEpochMilli()

    private fun record(
        id: Long,
        dateEpochMs: Long,
        number: String,
        callType: CallTypeKind,
        cachedName: String? = null,
        phoneAccountId: String? = "0",
    ) = ArchivedCallRecord(
        id = id,
        providerCallId = id,
        dateEpochMs = dateEpochMs,
        rawNumber = number,
        normalizedNumber = number,
        countryIso = "US",
        callType = callType,
        durationSeconds = if (callType == CallTypeKind.Missed || callType == CallTypeKind.Rejected) 0L else 45L,
        cachedName = cachedName,
        phoneAccountId = phoneAccountId,
        phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
        featuresMask = 0,
        featureFlags = emptyList(),
        originClassification = OriginClassification.CELLULAR_CANDIDATE,
        isRead = true,
        firstSeenEpochMs = dateEpochMs,
        lastSyncedEpochMs = dateEpochMs,
    )

    @Test
    fun `filters by query against resolved contact name, cached name, and digits`() {
        val directory = ContactDirectorySnapshot(
            namesByLookupKey = mapOf("k1" to "Alice Work"),
            lookupKeyByNumberKey = mapOf("+14155550101" to "k1"),
            numbersByLookupKey = mapOf("k1" to listOf("+14155550101")),
        )
        val records = listOf(
            record(1L, nowMs - 1_000L, "+14155550101", CallTypeKind.Outgoing, cachedName = null),
            record(2L, nowMs - 2_000L, "+14155550202", CallTypeKind.Incoming, cachedName = "Bob Local"),
            record(3L, nowMs - 3_000L, "Private", CallTypeKind.Missed, cachedName = null),
        )

        val byDirectoryName = HistoryFilterEngine.filter(
            records = records,
            query = "alice",
            typeFilter = HistoryCallTypeFilter.ALL,
            dateFilter = HistoryDateFilter.ALL_TIME,
            directory = directory,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )
        assertEquals(listOf(1L), byDirectoryName.map { it.id })

        val byCachedName = HistoryFilterEngine.filter(
            records = records,
            query = "bob",
            typeFilter = HistoryCallTypeFilter.ALL,
            dateFilter = HistoryDateFilter.ALL_TIME,
            directory = directory,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )
        assertEquals(listOf(2L), byCachedName.map { it.id })

        val byDigits = HistoryFilterEngine.filter(
            records = records,
            query = "0202",
            typeFilter = HistoryCallTypeFilter.ALL,
            dateFilter = HistoryDateFilter.ALL_TIME,
            directory = directory,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )
        assertEquals(listOf(2L), byDigits.map { it.id })
    }

    @Test
    fun `filters by date windows, call type, and sim account`() {
        val records = listOf(
            record(1L, Instant.parse("2026-12-14T08:00:00Z").toEpochMilli(), "+14155550101", CallTypeKind.Incoming, phoneAccountId = "0"),
            record(2L, Instant.parse("2026-12-10T10:00:00Z").toEpochMilli(), "+14155550102", CallTypeKind.Outgoing, phoneAccountId = "1"),
            record(3L, Instant.parse("2026-11-25T10:00:00Z").toEpochMilli(), "+14155550103", CallTypeKind.Rejected, phoneAccountId = "0"),
            record(4L, Instant.parse("2026-08-01T10:00:00Z").toEpochMilli(), "+14155550104", CallTypeKind.Blocked, phoneAccountId = "1"),
        )

        val todayOnly = HistoryFilterEngine.filter(
            records = records,
            query = "",
            typeFilter = HistoryCallTypeFilter.ALL,
            dateFilter = HistoryDateFilter.TODAY,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )
        assertEquals(listOf(1L), todayOnly.map { it.id })

        val sevenDays = HistoryFilterEngine.filter(
            records = records,
            query = "",
            typeFilter = HistoryCallTypeFilter.ALL,
            dateFilter = HistoryDateFilter.LAST_7_DAYS,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )
        assertEquals(listOf(1L, 2L), sevenDays.map { it.id })

        val rejectedBlocked = HistoryFilterEngine.filter(
            records = records,
            query = "",
            typeFilter = HistoryCallTypeFilter.REJECTED_BLOCKED,
            dateFilter = HistoryDateFilter.ALL_TIME,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )
        assertEquals(listOf(3L, 4L), rejectedBlocked.map { it.id })

        val sim1Only = HistoryFilterEngine.filter(
            records = records,
            query = "",
            typeFilter = HistoryCallTypeFilter.ALL,
            dateFilter = HistoryDateFilter.ALL_TIME,
            simFilterAccountId = "1",
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )
        assertEquals(listOf(2L, 4L), sim1Only.map { it.id })
    }
}
