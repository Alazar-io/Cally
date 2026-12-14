package com.callscope.app.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private fun sampleRecords() = listOf(
        BackupCallRecord(
            providerCallId = 101L,
            baseFingerprint = "abc123fingerprint",
            dedupKey = "abc123fingerprint",
            collisionOrdinal = 1,
            dateEpochMs = 1_700_000_123_456L,
            rawNumber = "+14155550101",
            normalizedNumber = "+14155550101",
            countryIso = "US",
            callType = 2,
            durationSeconds = 95L,
            cachedName = "Alice \"Work\" \\ Line\nTwo",
            phoneAccountId = "0",
            phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
            featuresMask = 64,
            originClassification = "CELLULAR_CANDIDATE",
            isRead = true,
            providerLastModifiedMs = 1_700_000_123_456L,
            firstSeenEpochMs = 1_700_000_124_000L,
            lastSyncedEpochMs = 1_700_000_125_000L,
        ),
        BackupCallRecord(
            providerCallId = null,
            baseFingerprint = "def456fingerprint",
            dedupKey = "def456fingerprint#2",
            collisionOrdinal = 2,
            dateEpochMs = 1_700_000_200_000L,
            rawNumber = "-1",
            normalizedNumber = null,
            countryIso = null,
            callType = 3,
            durationSeconds = 0L,
            cachedName = null,
            phoneAccountId = null,
            phoneAccountComponentName = null,
            featuresMask = 0,
            originClassification = "UNCLASSIFIED",
            isRead = false,
            providerLastModifiedMs = 1_700_000_200_000L,
            firstSeenEpochMs = 1_700_000_201_000L,
            lastSyncedEpochMs = 1_700_000_201_000L,
        ),
    )

    @Test
    fun `encode and decode round-trip preserves special characters, nulls, and checksum`() {
        val doc = BackupCodec.buildDocument(
            records = sampleRecords(),
            exportedAtEpochMs = 1_700_000_999_000L,
        )
        val encoded = BackupCodec.encode(doc)
        val decoded = BackupCodec.decodeAndValidate(encoded)

        assertTrue(decoded is BackupParseResult.Valid)
        val valid = decoded as BackupParseResult.Valid
        assertEquals(doc, valid.document)
    }

    @Test
    fun `tampered record fails integrity verification`() {
        val doc = BackupCodec.buildDocument(sampleRecords(), exportedAtEpochMs = 1_700_000_999_000L)
        val tampered = BackupCodec.encode(doc).replace("\"durationSeconds\": 95", "\"durationSeconds\": 999")

        val decoded = BackupCodec.decodeAndValidate(tampered)
        assertTrue(decoded is BackupParseResult.Invalid)
        assertTrue((decoded as BackupParseResult.Invalid).reason.contains("checksum", ignoreCase = true))
    }

    @Test
    fun `unsupported future formatVersion is rejected cleanly`() {
        val doc = BackupCodec.buildDocument(sampleRecords(), exportedAtEpochMs = 1_700_000_999_000L)
        val futureJson = BackupCodec.encode(doc).replace("\"formatVersion\": 1", "\"formatVersion\": 99")

        val decoded = BackupCodec.decodeAndValidate(futureJson)
        assertEquals(BackupParseResult.UnsupportedVersion(99), decoded)
    }

    @Test
    fun `mismatched count and malformed JSON fail safely`() {
        val doc = BackupCodec.buildDocument(sampleRecords(), exportedAtEpochMs = 1_700_000_999_000L)
        val badCount = BackupCodec.encode(doc).replace("\"recordCount\": 2", "\"recordCount\": 1")

        assertTrue(BackupCodec.decodeAndValidate(badCount) is BackupParseResult.Invalid)
        assertTrue(BackupCodec.decodeAndValidate("{truncated") is BackupParseResult.Invalid)
        assertTrue(BackupCodec.decodeAndValidate("{\"appId\":\"other\"}") is BackupParseResult.Invalid)
    }
}
