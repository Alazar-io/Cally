package com.callscope.app.domain.contacts

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.repository.ContactDirectorySnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactAnalyticsEngineTest {

    private fun record(
        id: Long,
        dateMs: Long,
        number: String,
        callType: CallTypeKind,
        durationSeconds: Long,
        cachedName: String? = null,
    ) = ArchivedCallRecord(
        id = id,
        providerCallId = id,
        dateEpochMs = dateMs,
        rawNumber = number,
        normalizedNumber = if (number.startsWith("+")) number else null,
        countryIso = "US",
        callType = callType,
        durationSeconds = durationSeconds,
        cachedName = cachedName,
        phoneAccountId = "0",
        phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
        featuresMask = 0,
        featureFlags = emptyList(),
        originClassification = OriginClassification.CELLULAR_CANDIDATE,
        isRead = true,
        firstSeenEpochMs = dateMs,
        lastSyncedEpochMs = dateMs,
    )

    @Test
    fun `groups multiple phone numbers under one lookup key and computes accurate stats`() {
        val directory = ContactDirectorySnapshot(
            namesByLookupKey = mapOf("alice-key" to "Alice"),
            lookupKeyByNumberKey = mapOf(
                "+14155550101" to "alice-key",
                "+14155550102" to "alice-key",
            ),
            numbersByLookupKey = mapOf("alice-key" to listOf("+14155550101", "+14155550102")),
        )

        val records = listOf(
            record(1L, 1_000L, "+14155550101", CallTypeKind.Outgoing, durationSeconds = 120L),
            record(2L, 2_000L, "+14155550102", CallTypeKind.Incoming, durationSeconds = 60L),
            record(3L, 3_000L, "+14155550101", CallTypeKind.Outgoing, durationSeconds = 0L), // attempted only
            record(4L, 4_000L, "+14155550102", CallTypeKind.Missed, durationSeconds = 0L),
            record(5L, 5_000L, "+14155550999", CallTypeKind.Incoming, durationSeconds = 30L, cachedName = null),
        )

        val profiles = ContactAnalyticsEngine.buildProfiles(
            records = records,
            directory = directory,
            maskNumbers = false,
            sortOption = ContactSortOption.MOST_CALLS,
        )

        assertEquals(2, profiles.size)
        val alice = profiles.first()
        assertEquals("Alice", alice.displayName)
        assertTrue(alice.isResolvedContact)
        assertEquals(listOf("+14155550101", "+14155550102"), alice.associatedNumbersDisplay)
        assertEquals(4, alice.totalCalls)
        assertEquals(2, alice.completedCalls) // incoming 60 + outgoing 120; 0s outgoing excluded
        assertEquals(1, alice.incomingCount)
        assertEquals(1, alice.outgoingCompletedCount)
        assertEquals(1, alice.outgoingAttemptedCount)
        assertEquals(1, alice.missedCount)
        assertEquals(180L, alice.totalDurationSeconds)
        assertEquals(90L, alice.averageCompletedDurationSeconds)
        assertEquals(120L, alice.longestCallSeconds)
        assertEquals(4_000L, alice.lastCallEpochMs)

        val unknownCaller = profiles[1]
        assertFalse(unknownCaller.isResolvedContact)
        assertEquals("+14155550999", unknownCaller.displayName)
    }

    @Test
    fun `falls back gracefully when contacts directory is empty and masks numbers when enabled`() {
        val records = listOf(
            record(1L, 1_000L, "+14155550123", CallTypeKind.Incoming, durationSeconds = 40L, cachedName = null),
            record(2L, 2_000L, "-1", CallTypeKind.Missed, durationSeconds = 0L, cachedName = null),
        )

        val masked = ContactAnalyticsEngine.buildProfiles(
            records = records,
            directory = ContactDirectorySnapshot(),
            maskNumbers = true,
            sortOption = ContactSortOption.RECENT,
        )

        assertEquals(2, masked.size)
        assertEquals("Unknown / Withheld", masked[0].displayName)
        assertTrue(masked[1].displayName.contains("0123"))
        assertFalse(masked[1].displayName.contains("555"))
    }
}
