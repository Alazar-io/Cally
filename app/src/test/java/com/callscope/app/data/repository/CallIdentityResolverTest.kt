package com.callscope.app.data.repository

import com.callscope.app.data.local.entity.CallRecordEntity
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.data.platform.calllog.ProviderCallRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallIdentityResolverTest {

    private fun sampleRow(
        providerId: Long = 10L,
        dateMs: Long = 1_700_000_000_000L,
        number: String = "+14155550100",
        callType: Int = 2,
        duration: Long = 45L,
        cachedName: String? = "Alice",
        isRead: Boolean = true,
    ) = ProviderCallRow(
        providerCallId = providerId,
        rawNumber = number,
        normalizedNumber = number,
        countryIso = "US",
        callType = callType,
        dateEpochMs = dateMs,
        durationSeconds = duration,
        cachedName = cachedName,
        phoneAccountId = "0",
        phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
        featuresMask = 64,
        isRead = isRead,
        providerLastModifiedMs = dateMs,
    )

    private fun entityFor(row: ProviderCallRow, localId: Long = 1L, ordinal: Int = 1): CallRecordEntity {
        val base = CallIdentityResolver.computeBaseFingerprint(row)
        return CallRecordEntity(
            id = localId,
            providerCallId = row.providerCallId,
            baseFingerprint = base,
            dedupKey = CallIdentityResolver.formatDedupKey(base, ordinal),
            collisionOrdinal = ordinal,
            dateEpochMs = row.dateEpochMs,
            rawNumber = row.rawNumber,
            normalizedNumber = row.normalizedNumber,
            countryIso = row.countryIso,
            callType = row.callType,
            durationSeconds = row.durationSeconds,
            cachedName = row.cachedName,
            phoneAccountId = row.phoneAccountId,
            phoneAccountComponentName = row.phoneAccountComponentName,
            featuresMask = row.featuresMask,
            originClassification = OriginClassification.CELLULAR_CANDIDATE.name,
            isRead = row.isRead,
            providerLastModifiedMs = row.providerLastModifiedMs,
            firstSeenEpochMs = 1_700_000_001_000L,
            lastSyncedEpochMs = 1_700_000_001_000L,
        )
    }

    @Test
    fun `base fingerprint is deterministic and sensitive to identity fields`() {
        val a = sampleRow(providerId = 10L)
        val b = sampleRow(providerId = 99L)
        val c = sampleRow(providerId = 10L, duration = 46L)

        assertEquals(
            CallIdentityResolver.computeBaseFingerprint(a),
            CallIdentityResolver.computeBaseFingerprint(b),
        )
        assertNotEquals(
            CallIdentityResolver.computeBaseFingerprint(a),
            CallIdentityResolver.computeBaseFingerprint(c),
        )
    }

    @Test
    fun `matches exact provider identity first`() {
        val row = sampleRow(providerId = 10L)
        val existing = entityFor(row, localId = 5L)

        val decision = CallIdentityResolver.resolveMatchOrNextOrdinal(
            row = row,
            providerIdentityMatch = existing,
            sameFingerprintCandidates = emptyList(),
            claimedLocalIdsInRun = emptySet(),
        )

        assertTrue(decision is CallIdentityResolver.ResolutionDecision.Match)
        assertEquals(5L, (decision as CallIdentityResolver.ResolutionDecision.Match).existing.id)
    }

    @Test
    fun `matches unclaimed fingerprint candidate when provider ID shifted`() {
        val original = sampleRow(providerId = 10L)
        val restored = sampleRow(providerId = 500L)
        val existing = entityFor(original, localId = 7L)

        val decision = CallIdentityResolver.resolveMatchOrNextOrdinal(
            row = restored,
            providerIdentityMatch = null,
            sameFingerprintCandidates = listOf(existing),
            claimedLocalIdsInRun = emptySet(),
        )

        assertTrue(decision is CallIdentityResolver.ResolutionDecision.Match)
        assertEquals(7L, (decision as CallIdentityResolver.ResolutionDecision.Match).existing.id)
    }

    @Test
    fun `allocates collision ordinal when identical fingerprint already claimed in current run`() {
        val first = sampleRow(providerId = 10L)
        val second = sampleRow(providerId = 11L)
        val existingFirst = entityFor(first, localId = 7L, ordinal = 1)

        val decision = CallIdentityResolver.resolveMatchOrNextOrdinal(
            row = second,
            providerIdentityMatch = null,
            sameFingerprintCandidates = listOf(existingFirst),
            claimedLocalIdsInRun = setOf(7L),
        )

        assertTrue(decision is CallIdentityResolver.ResolutionDecision.InsertNew)
        assertEquals(2, (decision as CallIdentityResolver.ResolutionDecision.InsertNew).collisionOrdinal)
    }

    @Test
    fun `detects mutable field changes accurately`() {
        val row = sampleRow(providerId = 10L, cachedName = "Alice", isRead = false)
        val existing = entityFor(row, localId = 1L)
        val base = CallIdentityResolver.computeBaseFingerprint(row)

        assertFalse(CallIdentityResolver.hasMutableChanges(existing, row, base))

        val renamed = row.copy(cachedName = "Alice Work", isRead = true)
        assertTrue(
            CallIdentityResolver.hasMutableChanges(
                existing,
                renamed,
                CallIdentityResolver.computeBaseFingerprint(renamed),
            ),
        )
    }

    @Test
    fun `returns AlreadyProcessedInRun when provider identity already claimed in same run`() {
        val row = sampleRow(providerId = 10L)
        val existing = entityFor(row, localId = 5L)

        val decision = CallIdentityResolver.resolveMatchOrNextOrdinal(
            row = row,
            providerIdentityMatch = existing,
            sameFingerprintCandidates = emptyList(),
            claimedLocalIdsInRun = setOf(5L),
        )

        assertTrue(decision is CallIdentityResolver.ResolutionDecision.AlreadyProcessedInRun)
    }

    @Test
    fun `allocateNextAvailableOrdinal skips existing ordinals excluding self`() {
        val row = sampleRow(providerId = 10L)
        val existing1 = entityFor(row, localId = 1L, ordinal = 1)
        val existing2 = entityFor(row, localId = 2L, ordinal = 2)

        assertEquals(
            3,
            CallIdentityResolver.allocateNextAvailableOrdinal(listOf(existing1, existing2)),
        )
        assertEquals(
            1,
            CallIdentityResolver.allocateNextAvailableOrdinal(listOf(existing1, existing2), excludeEntityId = 1L),
        )
    }
}
